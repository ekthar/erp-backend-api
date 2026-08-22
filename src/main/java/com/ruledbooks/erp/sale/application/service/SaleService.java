package com.ruledbooks.erp.sale.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.inventory.application.dto.InventoryDto;
import com.ruledbooks.erp.inventory.application.service.InventoryMovementService;
import com.ruledbooks.erp.inventory.domain.model.InventoryMovement;
import com.ruledbooks.erp.inventory.domain.repository.InventoryMovementRepository;
import com.ruledbooks.erp.register.domain.model.RegisterSession;
import com.ruledbooks.erp.register.domain.repository.RegisterSessionRepository;
import com.ruledbooks.erp.sale.application.dto.SaleDto;
import com.ruledbooks.erp.sale.domain.exception.SaleExceptions;
import com.ruledbooks.erp.sale.domain.model.Sale;
import com.ruledbooks.erp.sale.domain.model.SaleLine;
import com.ruledbooks.erp.sale.domain.model.SaleTax;
import com.ruledbooks.erp.sale.domain.repository.SaleNumberRepository;
import com.ruledbooks.erp.sale.domain.repository.SaleOutboxRepository;
import com.ruledbooks.erp.sale.domain.repository.SalePriceRepository;
import com.ruledbooks.erp.sale.domain.repository.SaleRepository;
import com.ruledbooks.erp.sale.domain.repository.SaleTaxRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class SaleService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final String DRAFT = "DRAFT";
    private static final String COMPLETED = "COMPLETED";
    private static final String PAYMENT_FAILED = "PAYMENT_FAILED";
    private static final String VOIDED = "VOIDED";

    private final SaleRepository saleRepository;
    private final SaleTaxRepository saleTaxRepository;
    private final SaleNumberRepository saleNumberRepository;
    private final SaleOutboxRepository outboxRepository;
    private final SalePriceRepository salePriceRepository;
    private final RegisterSessionRepository sessionRepository;
    private final InventoryMovementRepository movementRepository;
    private final InventoryMovementService inventoryMovementService;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<SalePaymentPort> paymentPortProvider;
    private final SaleFailureStateService saleFailureStateService;

    public SaleService(SaleRepository saleRepository,
                       SaleTaxRepository saleTaxRepository,
                       SaleNumberRepository saleNumberRepository,
                       SaleOutboxRepository outboxRepository,
                       SalePriceRepository salePriceRepository,
                       RegisterSessionRepository sessionRepository,
                       InventoryMovementRepository movementRepository,
                       InventoryMovementService inventoryMovementService,
                       AuditLogWriter auditLogWriter,
                       ObjectMapper objectMapper,
                       ObjectProvider<SalePaymentPort> paymentPortProvider,
                       SaleFailureStateService saleFailureStateService) {
        this.saleRepository = saleRepository;
        this.saleTaxRepository = saleTaxRepository;
        this.saleNumberRepository = saleNumberRepository;
        this.outboxRepository = outboxRepository;
        this.salePriceRepository = salePriceRepository;
        this.sessionRepository = sessionRepository;
        this.movementRepository = movementRepository;
        this.inventoryMovementService = inventoryMovementService;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
        this.paymentPortProvider = paymentPortProvider;
        this.saleFailureStateService = saleFailureStateService;
    }

    @Transactional
    public SaleDto.SaleResponse create(SaleDto.CreateSaleRequest request) {
        Long organizationId = requiredOrganizationId();
        saleRepository.lockIdempotencyKey(organizationId, request.idempotencyKey().trim());
        Sale existing = saleRepository.findByIdempotencyKey(request.idempotencyKey().trim(), organizationId)
                .orElse(null);
        if (existing != null) {
            return mapToResponse(existing);
        }

        RegisterSession session = validateSession(request.storeId(), request.registerId(), request.registerSessionId(), request.businessDate());
        List<SaleLine> lines = buildLines(request.lines());
        validateLineReferences(lines, organizationId);
        validateDraftPrices(request, organizationId);
        List<SaleTax> taxes = buildTaxes(request.taxes());
        Totals totals = totals(lines);
        validateTaxTotal(totals.tax(), taxes);
        OffsetDateTime now = OffsetDateTime.now();
        LocalDate saleBusinessDate = request.businessDate() == null ? session.getBusinessDate() : request.businessDate();
        LocalDate financialYearStart = financialYearStart(saleBusinessDate);
        long sequence = saleNumberRepository.nextNumber(organizationId, request.storeId(), financialYearStart);
        String saleNo = "SL-" + sequence;
        Sale draft = new Sale(
                null,
                organizationId,
                request.storeId(),
                request.registerId(),
                request.registerSessionId(),
                saleNo,
                normalize(request.saleType()),
                DRAFT,
                request.customerId(),
                request.employeeId(),
                saleBusinessDate,
                now,
                totals.subtotal(),
                totals.discount(),
                totals.tax(),
                BigDecimal.ZERO.setScale(2),
                totals.grandTotal(),
                request.currency().trim().toUpperCase(Locale.ROOT),
                null,
                request.idempotencyKey().trim(),
                0L,
                now,
                now,
                lines
        );
        Sale saved = saleRepository.create(draft);
        saleTaxRepository.createAll(saved.getId(), taxes);
        reserveDraftStock(session, lines);
        auditLogWriter.write(organizationId, currentUserId(), "SALE", saved.getId(), "CREATE", null, toAuditJson(saved));
        return mapToResponse(saved);
    }

    @Transactional
    public SaleDto.CompletionResponse complete(Long id, SaleDto.CompletionRequest request) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        Sale sale = saleRepository.findById(id, organizationId).orElseThrow(() -> new SaleExceptions.NotFound(id));
        if (COMPLETED.equals(sale.getStatus())) {
            SalePaymentPort paymentPort = paymentPortProvider.getIfAvailable();
            if (paymentPort != null) {
                var previousCapture = paymentPort.findCapture(organizationId, sale.getId(), completionKey(sale));
                if (previousCapture.isPresent()) {
                    SalePaymentPort.PaymentCaptureResult result = previousCapture.get();
                    return new SaleDto.CompletionResponse(mapToResponse(sale), result.tenderedAmount(), result.changeAmount());
                }
            }
            return new SaleDto.CompletionResponse(mapToResponse(sale), sale.getGrandTotal(), BigDecimal.ZERO.setScale(2));
        }
        if (!DRAFT.equals(sale.getStatus()) && !PAYMENT_FAILED.equals(sale.getStatus())) {
            throw new SaleExceptions.InvalidState(id, sale.getStatus());
        }
        RegisterSession session = validateSession(sale.getStoreId(), sale.getRegisterId(),
                sale.getRegisterSessionId(), sale.getBusinessDate());
        Long warehouseId = session.getRegister().getWarehouseId();
        if (warehouseId == null) {
            throw new SaleExceptions.Conflict("Register has no inventory warehouse configured");
        }
        validateStoredPrices(sale, organizationId);
        validatePaymentTotal(sale.getGrandTotal(), request.payments());

        SalePaymentPort paymentPort = paymentPortProvider.getIfAvailable();
        if (paymentPort == null) {
            throw new IllegalStateException("Payment integration is not configured for sale completion");
        }
        PaymentSettlement settlement = preparePaymentSettlement(
                organizationId, sale.getGrandTotal(), request.payments(), paymentPort, userId);
        SalePaymentPort.PaymentCaptureResult captured;
        var previousCapture = paymentPort.findCapture(organizationId, sale.getId(), completionKey(sale));
        if (previousCapture.isPresent()) {
            captured = previousCapture.get();
            if (!settlementMatches(captured, settlement)) {
                throw new SaleExceptions.Conflict("Completion idempotency key was already used with different payment totals");
            }
        } else {
            try {
                captured = paymentPort.capture(
                        organizationId, sale.getId(), sale.getCurrency(), sale.getGrandTotal(),
                        completionKey(sale), settlement.tenderedAmount(),
                        settlement.changeAmount(), settlement.appliedAllocations());
            } catch (RuntimeException exception) {
                String message = exception.getMessage() == null ? "Payment capture failed" : exception.getMessage();
                saleFailureStateService.markPaymentFailed(sale, organizationId, userId, request.expectedVersion(), message);
                throw new SaleExceptions.PaymentFailed(message);
            }
        }
        if (captured == null || !captured.successful()) {
            String message = captured == null ? "Payment capture failed" : captured.message();
            saleFailureStateService.markPaymentFailed(sale, organizationId, userId, request.expectedVersion(), message);
            throw new SaleExceptions.PaymentFailed(message);
        }
        if (!settlementMatches(captured, settlement)) {
            String message = "Payment capture settlement does not reconcile with the sale";
            saleFailureStateService.markPaymentFailed(sale, organizationId, userId, request.expectedVersion(), message);
            throw new SaleExceptions.PaymentFailed(message);
        }

        for (SaleLine line : sale.getLines()) {
            BigDecimal stockQuantity = line.getQuantity().add(line.getFreeQuantity()).negate();
            BigDecimal unitCost = line.getQuantity().signum() == 0
                    ? BigDecimal.ZERO
                    : line.getCostAmount().divide(line.getQuantity(), 6, RoundingMode.HALF_UP);
            inventoryMovementService.consumeReserved(new InventoryDto.CreateMovementRequest(
                    warehouseId,
                    line.getProductId(),
                    line.getProductBatchId(),
                    line.getProductUnitId(),
                    "SALE",
                    stockQuantity,
                    unitCost,
                    "SALE",
                    sale.getId(),
                    sale.getSoldAt(),
                    "sale:" + sale.getId() + ":line:" + line.getLineNo()
            ));
        }
        Sale completed = saleRepository.updateStatus(
                        sale.getId(), organizationId, COMPLETED, request.expectedVersion(), OffsetDateTime.now())
                .orElseThrow(() -> new SaleExceptions.VersionConflict(id));
        outboxRepository.append(organizationId, "SALE", completed.getId(), "SALE_COMPLETED", 1,
                toSaleEventJson(completed), completed.getSoldAt());
        auditLogWriter.write(organizationId, userId, "SALE", id, "COMPLETE", toAuditJson(sale), toAuditJson(completed));
        return new SaleDto.CompletionResponse(mapToResponse(completed), settlement.tenderedAmount(), settlement.changeAmount());
    }

    @Transactional
    public SaleDto.SaleResponse voidSale(Long id, SaleDto.VoidRequest request) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        Sale sale = saleRepository.findById(id, organizationId).orElseThrow(() -> new SaleExceptions.NotFound(id));
        if (VOIDED.equals(sale.getStatus())) {
            return mapToResponse(sale);
        }
        if (!DRAFT.equals(sale.getStatus()) && !PAYMENT_FAILED.equals(sale.getStatus())) {
            throw new SaleExceptions.InvalidState(id, sale.getStatus());
        }

        if (DRAFT.equals(sale.getStatus()) || PAYMENT_FAILED.equals(sale.getStatus())) {
            RegisterSession session = loadSession(sale);
            releaseDraftStock(session, sale.getLines());
        }

        Sale voided = saleRepository.updateStatus(
                        sale.getId(), organizationId, VOIDED, request.expectedVersion(), OffsetDateTime.now())
                .orElseThrow(() -> new SaleExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, userId, "SALE", id, "VOID", toAuditJson(sale), toAuditJson(voided));
        return mapToResponse(voided);
    }

    @Transactional(readOnly = true)
    public SaleDto.SaleResponse get(Long id) {
        return mapToResponse(getSale(id, requiredOrganizationId()));
    }

    @Transactional(readOnly = true)
    public PageResponse<SaleDto.SaleResponse> list(String status, Long storeId, Long registerId,
                                                    Long employeeId, LocalDate businessDate,
                                                    String search, int page, int size) {
        validatePage(page, size);
        Long organizationId = requiredOrganizationId();
        List<SaleDto.SaleResponse> content = saleRepository
                .findAll(organizationId, normalizeOptional(status), storeId, registerId, employeeId,
                        businessDate, search, size, page * size)
                .stream().map(this::mapToResponse).toList();
        long total = saleRepository.count(organizationId, normalizeOptional(status), storeId, registerId,
                employeeId, businessDate, search);
        return PageResponse.of(content, page, size, total);
    }

    private void reserveDraftStock(RegisterSession session, List<SaleLine> lines) {
        Long warehouseId = session.getRegister().getWarehouseId();
        if (warehouseId == null) {
            throw new SaleExceptions.Conflict("Register has no inventory warehouse configured");
        }
        for (SaleLine line : lines) {
            inventoryMovementService.reserve(warehouseId, line.getProductId(), line.getProductBatchId(),
                    line.getProductUnitId(), line.getQuantity().add(line.getFreeQuantity()));
        }
    }

    private void releaseDraftStock(RegisterSession session, List<SaleLine> lines) {
        Long warehouseId = session.getRegister().getWarehouseId();
        if (warehouseId == null) {
            throw new SaleExceptions.Conflict("Register has no inventory warehouse configured");
        }
        for (SaleLine line : lines) {
            inventoryMovementService.releaseReservation(warehouseId, line.getProductId(), line.getProductBatchId(),
                    line.getProductUnitId(), line.getQuantity().add(line.getFreeQuantity()));
        }
    }

    private RegisterSession loadSession(Sale sale) {
        return validateSession(sale.getStoreId(), sale.getRegisterId(), sale.getRegisterSessionId(), sale.getBusinessDate());
    }

    private RegisterSession validateSession(Long storeId, Long registerId, Long sessionId, LocalDate businessDate) {
        RegisterSession session = sessionRepository.findByIdAndStoreId(sessionId, storeId)
                .orElseThrow(() -> new SaleExceptions.SessionNotFound(sessionId));
        if (!registerId.equals(session.getRegisterId())) {
            throw new SaleExceptions.Conflict("Register session does not belong to register " + registerId);
        }
        if (!"OPEN".equals(session.getStatus())) {
            throw new SaleExceptions.SessionClosed(sessionId);
        }
        if (businessDate != null && !businessDate.equals(session.getBusinessDate())) {
            throw new SaleExceptions.Conflict("Sale business date does not match register session");
        }
        return session;
    }

    private List<SaleLine> buildLines(List<SaleDto.CreateSaleLineRequest> requests) {
        return requests.stream().map(request -> {
            BigDecimal gross = request.quantity().multiply(request.unitPrice()).setScale(2, RoundingMode.HALF_UP);
            if (request.discountAmount().compareTo(gross) > 0) {
                throw new SaleExceptions.InvalidLine("Discount cannot exceed gross amount for line " + request.lineNo());
            }
            BigDecimal expectedTaxable = gross.subtract(request.discountAmount()).setScale(2, RoundingMode.HALF_UP);
            if (expectedTaxable.compareTo(request.taxableAmount().setScale(2, RoundingMode.HALF_UP)) != 0) {
                throw new SaleExceptions.InvalidLine("Taxable amount does not reconcile for line " + request.lineNo());
            }
            BigDecimal net = request.taxableAmount().add(request.taxAmount()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal margin = net.subtract(request.costAmount()).setScale(2, RoundingMode.HALF_UP);
            return new SaleLine(null, null, request.lineNo(), request.productId(), request.productVariantId(),
                    request.productBatchId(), request.productUnitId(), request.barcode(), request.quantity(),
                    request.freeQuantity(), request.unitPrice(), gross, request.discountAmount(),
                    request.taxableAmount(), request.taxAmount(), net, request.costAmount(), margin,
                    OffsetDateTime.now());
        }).toList();
    }

    private List<SaleTax> buildTaxes(List<SaleDto.TaxSnapshotRequest> requests) {
        if (requests == null) {
            return List.of();
        }
        return requests.stream().map(tax -> new SaleTax(
                tax.taxCode().trim().toUpperCase(Locale.ROOT),
                tax.taxComponent().trim().toUpperCase(Locale.ROOT),
                tax.rate(),
                tax.taxableAmount().setScale(2, RoundingMode.HALF_UP),
                tax.taxAmount().setScale(2, RoundingMode.HALF_UP)
        )).toList();
    }

    private void validateTaxTotal(BigDecimal saleTax, List<SaleTax> taxes) {
        BigDecimal snapshotTax = taxes.stream().map(SaleTax::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        if (snapshotTax.compareTo(saleTax.setScale(2, RoundingMode.HALF_UP)) != 0) {
            throw new SaleExceptions.Conflict("Tax snapshots must equal the sale tax total");
        }
    }

    private LocalDate financialYearStart(LocalDate businessDate) {
        return businessDate.getMonthValue() >= 4
                ? LocalDate.of(businessDate.getYear(), 4, 1)
                : LocalDate.of(businessDate.getYear() - 1, 4, 1);
    }

    private void validateDraftPrices(SaleDto.CreateSaleRequest request, Long organizationId) {
        for (SaleDto.CreateSaleLineRequest line : request.lines()) {
            BigDecimal current = salePriceRepository.findCurrentPrice(
                    organizationId, request.storeId(), request.registerId(), line.productId(),
                    line.productUnitId(), line.productBatchId(), line.quantity()
            ).orElseThrow(() -> new SaleExceptions.Conflict(
                    "No active backend selling price exists for product " + line.productId()));
            if (current.compareTo(line.unitPrice()) != 0) {
                throw new SaleExceptions.StalePrice(line.productId(), line.unitPrice(), current);
            }
        }
    }

    private void validateStoredPrices(Sale sale, Long organizationId) {
        for (SaleLine line : sale.getLines()) {
            BigDecimal current = salePriceRepository.findCurrentPrice(
                    organizationId, sale.getStoreId(), sale.getRegisterId(), line.getProductId(),
                    line.getProductUnitId(), line.getProductBatchId(), line.getQuantity()
            ).orElseThrow(() -> new SaleExceptions.Conflict(
                    "No active backend selling price exists for product " + line.getProductId()));
            if (current.compareTo(line.getUnitPrice()) != 0) {
                throw new SaleExceptions.StalePrice(line.getProductId(), line.getUnitPrice(), current);
            }
        }
    }

    private void validateLineReferences(List<SaleLine> lines, Long organizationId) {
        for (SaleLine line : lines) {
            if (!movementRepository.productExists(line.getProductId(), organizationId)) {
                throw new SaleExceptions.InvalidLine("Product not found: " + line.getProductId());
            }
            if (!movementRepository.productUnitBelongsToProduct(line.getProductUnitId(), line.getProductId(), organizationId)) {
                throw new SaleExceptions.InvalidLine("Product unit does not belong to product: " + line.getProductUnitId());
            }
            if (line.getProductBatchId() != null
                    && !movementRepository.productBatchBelongsToProduct(line.getProductBatchId(), line.getProductId(), organizationId)) {
                throw new SaleExceptions.InvalidLine("Product batch does not belong to product: " + line.getProductBatchId());
            }
        }
    }

    private Totals totals(List<SaleLine> lines) {
        BigDecimal subtotal = lines.stream().map(SaleLine::getGrossAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discount = lines.stream().map(SaleLine::getDiscountAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal tax = lines.stream().map(SaleLine::getTaxAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal grand = lines.stream().map(SaleLine::getNetAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Totals(subtotal.setScale(2), discount.setScale(2), tax.setScale(2), grand.setScale(2));
    }

    private void validatePaymentTotal(BigDecimal grandTotal, List<SaleDto.PaymentAllocationRequest> payments) {
        payments.forEach(payment -> {
            String status = normalize(payment.status());
            if (!"SUCCESS".equals(status) && !"COMPLETED".equals(status)) {
                throw new SaleExceptions.Conflict("Only successful payment allocations can complete a POS sale");
            }
        });
        BigDecimal paid = payments.stream().map(SaleDto.PaymentAllocationRequest::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        if (paid.compareTo(grandTotal.setScale(2, RoundingMode.HALF_UP)) < 0) {
            throw new SaleExceptions.Conflict("Payment allocations must cover sale grand total");
        }
    }

    private String completionKey(Sale sale) {
        return "sale-completion:" + sale.getId();
    }

    private boolean settlementMatches(SalePaymentPort.PaymentCaptureResult captured,
                                      PaymentSettlement settlement) {
        return captured.tenderedAmount() != null
                && captured.appliedAmount() != null
                && captured.changeAmount() != null
                && captured.tenderedAmount().compareTo(settlement.tenderedAmount()) == 0
                && captured.appliedAmount().compareTo(settlement.appliedAllocations().stream()
                        .map(SalePaymentPort.PaymentAllocation::amount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)) == 0
                && captured.changeAmount().compareTo(settlement.changeAmount()) == 0;
    }

    private PaymentSettlement preparePaymentSettlement(Long organizationId, BigDecimal grandTotal,
                                                        List<SaleDto.PaymentAllocationRequest> payments,
                                                        SalePaymentPort paymentPort, Long userId) {
        BigDecimal remaining = grandTotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal tendered = BigDecimal.ZERO.setScale(2);
        BigDecimal change = BigDecimal.ZERO.setScale(2);
        List<SalePaymentPort.PaymentAllocation> applied = new java.util.ArrayList<>();

        for (SaleDto.PaymentAllocationRequest payment : payments) {
            BigDecimal amount = payment.amount().setScale(2, RoundingMode.HALF_UP);
            tendered = tendered.add(amount);
            String methodType = paymentPort.paymentMethodType(organizationId, payment.paymentMethodId());
            if (methodType == null || methodType.isBlank()) {
                throw new SaleExceptions.Conflict("Payment method is not active for the organization");
            }
            BigDecimal appliedAmount = amount.min(remaining);
            BigDecimal excess = amount.subtract(appliedAmount).setScale(2, RoundingMode.HALF_UP);
            if (excess.signum() > 0 && !"CASH".equalsIgnoreCase(methodType)) {
                throw new SaleExceptions.Conflict("Non-cash payments cannot exceed the remaining sale balance");
            }
            if (appliedAmount.signum() > 0) {
                applied.add(new SalePaymentPort.PaymentAllocation(
                        payment.paymentMethodId(), appliedAmount, payment.referenceNo(),
                        payment.authorizationCode(), normalize(payment.status()), payment.paidAt(),
                        payment.receivedBy() == null ? userId : payment.receivedBy()));
            }
            remaining = remaining.subtract(appliedAmount).setScale(2, RoundingMode.HALF_UP);
            change = change.add(excess).setScale(2, RoundingMode.HALF_UP);
        }
        if (remaining.signum() > 0) {
            throw new SaleExceptions.Conflict("Payment allocations must cover sale grand total");
        }
        BigDecimal appliedAmount = applied.stream().map(SalePaymentPort.PaymentAllocation::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        return new PaymentSettlement(List.copyOf(applied), tendered, appliedAmount, change);
    }

    private Sale getSale(Long id, Long organizationId) {
        return saleRepository.findById(id, organizationId).orElseThrow(() -> new SaleExceptions.NotFound(id));
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long requiredUserId() {
        return CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("Authenticated user context is required"));
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String normalize(String value) { return value.trim().toUpperCase(Locale.ROOT); }
    private String normalizeOptional(String value) { return value == null || value.isBlank() ? null : normalize(value); }

    private String toAuditJson(Sale sale) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", sale.getId());
        snapshot.put("storeId", sale.getStoreId());
        snapshot.put("registerId", sale.getRegisterId());
        snapshot.put("registerSessionId", sale.getRegisterSessionId());
        snapshot.put("saleNo", sale.getSaleNo());
        snapshot.put("status", sale.getStatus());
        snapshot.put("grandTotal", sale.getGrandTotal());
        snapshot.put("currency", sale.getCurrency());
        snapshot.put("version", sale.getVersion());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize sale audit snapshot", exception);
        }
    }

    private String toSaleEventJson(Sale sale) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventType", "SALE_COMPLETED");
        event.put("saleId", sale.getId());
        event.put("saleNo", sale.getSaleNo());
        event.put("storeId", sale.getStoreId());
        event.put("businessDate", sale.getBusinessDate());
        event.put("currency", sale.getCurrency());
        event.put("subtotal", sale.getSubtotal());
        event.put("discountAmount", sale.getDiscountAmount());
        event.put("taxAmount", sale.getTaxAmount());
        event.put("grandTotal", sale.getGrandTotal());
        event.put("lines", sale.getLines());
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize sale completion event", exception);
        }
    }

    private SaleDto.SaleResponse mapToResponse(Sale sale) {
        List<SaleDto.SaleLineResponse> lines = sale.getLines().stream().map(line -> new SaleDto.SaleLineResponse(
                line.getId(), line.getLineNo(), line.getProductId(), line.getProductVariantId(),
                line.getProductBatchId(), line.getProductUnitId(), line.getBarcode(), line.getQuantity(),
                line.getFreeQuantity(), line.getUnitPrice(), line.getGrossAmount(), line.getDiscountAmount(),
                line.getTaxableAmount(), line.getTaxAmount(), line.getNetAmount(), line.getCostAmount(),
                line.getMarginAmount(), line.getCreatedAt())).toList();
        return new SaleDto.SaleResponse(sale.getId(), sale.getOrganizationId(), sale.getStoreId(), sale.getRegisterId(),
                sale.getRegisterSessionId(), sale.getSaleNo(), sale.getSaleType(), sale.getStatus(), sale.getCustomerId(),
                sale.getEmployeeId(), sale.getBusinessDate(), sale.getSoldAt(), sale.getSubtotal(), sale.getDiscountAmount(),
                sale.getTaxAmount(), sale.getRoundingAmount(), sale.getGrandTotal(), sale.getCurrency(), sale.getOriginalSaleId(),
                sale.getIdempotencyKey(), sale.getVersion(), sale.getCreatedAt(), sale.getUpdatedAt(), lines);
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page must be >= 0 and size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private record Totals(BigDecimal subtotal, BigDecimal discount, BigDecimal tax, BigDecimal grandTotal) {}

    private record PaymentSettlement(List<SalePaymentPort.PaymentAllocation> appliedAllocations,
                                     BigDecimal tenderedAmount, BigDecimal appliedAmount,
                                     BigDecimal changeAmount) {}
}
