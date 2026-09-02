package com.none.erp.sale.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.inventory.application.dto.InventoryDto;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.inventory.domain.repository.InventoryMovementRepository;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.register.domain.model.RegisterSessionStatus;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.PaymentAllocationStatus;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleLine;
import com.none.erp.sale.domain.model.SaleStatus;
import com.none.erp.sale.domain.model.SaleTax;
import com.none.erp.shared.domain.status.StatusTransitions;
import com.none.erp.sale.domain.repository.SaleNumberRepository;
import com.none.erp.sale.domain.repository.SaleOutboxRepository;
import com.none.erp.sale.domain.repository.SalePriceRepository;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.sale.domain.repository.SaleTaxRepository;
import com.none.erp.sale.event.SaleCompletedEvent;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.event.DomainEventPublisher;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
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
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.util.FinancialYearUtil;

@Service
public class SaleService {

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
    private final SaleCalculator saleCalculator;
    private final SaleTaxContextResolver taxContextResolver;
    private final SaleRecalculationService recalculationService;
    private final DomainEventPublisher domainEventPublisher;
    private final ObjectProvider<SalePricingSnapshotWriter> pricingSnapshotWriterProvider;
    private final boolean cashRoundingEnabled;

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
                       SaleFailureStateService saleFailureStateService,
                       SaleCalculator saleCalculator,
                       SaleTaxContextResolver taxContextResolver,
                       SaleRecalculationService recalculationService,
                       DomainEventPublisher domainEventPublisher,
                       ObjectProvider<SalePricingSnapshotWriter> pricingSnapshotWriterProvider,
                       @org.springframework.beans.factory.annotation.Value(
                               "${app.sale.cash-rounding.enabled:false}") boolean cashRoundingEnabled) {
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
        this.saleCalculator = saleCalculator;
        this.taxContextResolver = taxContextResolver;
        this.recalculationService = recalculationService;
        this.domainEventPublisher = domainEventPublisher;
        this.pricingSnapshotWriterProvider = pricingSnapshotWriterProvider;
        this.cashRoundingEnabled = cashRoundingEnabled;
    }

    /**
     * Recalculates and persists authoritative totals/taxes for a DRAFT sale, then returns
     * the refreshed sale. Delegates the org-scoped, version-checked, audited persistence to
     * {@link SaleRecalculationService} and only maps the response here.
     */
    @Transactional
    public SaleDto.SaleResponse recalculate(Long id, Long expectedVersion) {
        Long organizationId = requiredOrganizationId();
        recalculationService.recalculateAndPersist(id, expectedVersion);
        return mapToResponse(getSale(id, organizationId));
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
        OffsetDateTime now = OffsetDateTime.now();
        LocalDate saleBusinessDate = request.businessDate() == null ? session.getBusinessDate() : request.businessDate();

        List<SaleLine> rawLines = buildRawLines(request.lines(), now);
        validateLineReferences(rawLines, organizationId);
        validateDraftPrices(request, organizationId);

        SaleCalculator.Result calculation = computeAuthoritativeTotals(
                organizationId, request, rawLines, saleBusinessDate);
        List<SaleLine> lines = applyServerAmounts(rawLines, calculation, now);
        List<SaleTax> taxes = calculation.taxes();
        RoundedTotals roundedTotals = applyCashRounding(toTotals(calculation.totals()));
        Totals totals = roundedTotals.totals();
        reconcileClientTotals(request, totals, taxes);
        LocalDate financialYearStart = FinancialYearUtil.financialYearStart(saleBusinessDate);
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
                SaleStatus.DRAFT.code(),
                request.customerId(),
                request.employeeId(),
                saleBusinessDate,
                now,
                totals.subtotal(),
                totals.discount(),
                totals.tax(),
                roundedTotals.roundingAmount(),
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
        SalePricingSnapshotWriter pricingSnapshotWriter = pricingSnapshotWriterProvider.getIfAvailable();
        if (pricingSnapshotWriter != null) {
            pricingSnapshotWriter.capture(saved);
        }
        reserveDraftStock(session, lines);
        auditLogWriter.write(organizationId, currentUserId(), "SALE", saved.getId(), ActionType.CREATE.name(), null, toAuditJson(saved));
        return mapToResponse(saved);
    }

    @Transactional
    public SaleDto.CompletionResponse complete(Long id, SaleDto.CompletionRequest request) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        Sale sale = saleRepository.findById(id, organizationId).orElseThrow(() -> new SaleExceptions.NotFound(id));
        SaleStatus currentStatus = SaleStatus.fromCode(sale.getStatus());
        if (currentStatus == SaleStatus.COMPLETED) {
            SalePaymentPort paymentPort = paymentPortProvider.getIfAvailable();
            if (paymentPort != null) {
                var previousCapture = paymentPort.findCapture(organizationId, sale.getId(), completionKey(sale));
                if (previousCapture.isPresent()) {
                    SalePaymentPort.PaymentCaptureResult result = previousCapture.get();
                    return new SaleDto.CompletionResponse(mapToResponse(sale), result.tenderedAmount(), result.changeAmount());
                }
            }
            return new SaleDto.CompletionResponse(mapToResponse(sale), sale.getGrandTotal(), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }
        StatusTransitions.require(currentStatus, SaleStatus.COMPLETED,
                () -> new SaleExceptions.InvalidState(id, sale.getStatus()));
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
                        sale.getId(), organizationId, SaleStatus.COMPLETED.code(), request.expectedVersion(), OffsetDateTime.now())
                .orElseThrow(() -> new SaleExceptions.VersionConflict(id));
        outboxRepository.append(organizationId, "SALE", completed.getId(), "SALE_COMPLETED", 1,
                toSaleEventJson(completed), completed.getSoldAt());
        domainEventPublisher.publish(toSaleCompletedEvent(completed));
        auditLogWriter.write(organizationId, userId, "SALE", id, ActionType.COMPLETE.name(), toAuditJson(sale), toAuditJson(completed));
        return new SaleDto.CompletionResponse(mapToResponse(completed), settlement.tenderedAmount(), settlement.changeAmount());
    }

    @Transactional
    public SaleDto.SaleResponse voidSale(Long id, SaleDto.VoidRequest request) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        Sale sale = saleRepository.findById(id, organizationId).orElseThrow(() -> new SaleExceptions.NotFound(id));
        SaleStatus currentStatus = SaleStatus.fromCode(sale.getStatus());
        if (currentStatus == SaleStatus.VOIDED) {
            return mapToResponse(sale);
        }
        StatusTransitions.require(currentStatus, SaleStatus.VOIDED,
                () -> new SaleExceptions.InvalidState(id, sale.getStatus()));

        RegisterSession session = loadSession(sale);
        releaseDraftStock(session, sale.getLines());

        Sale voided = saleRepository.updateStatus(
                        sale.getId(), organizationId, SaleStatus.VOIDED.code(), request.expectedVersion(), OffsetDateTime.now())
                .orElseThrow(() -> new SaleExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, userId, "SALE", id, ActionType.VOID.name(), toAuditJson(sale), toAuditJson(voided));
        return mapToResponse(voided);
    }

    @Transactional(readOnly = true)
    public SaleDto.SaleResponse get(Long id) {
        return mapToResponse(getSale(id, effectiveOrganizationId()));
    }

    @Transactional(readOnly = true)
    public PageResponse<SaleDto.SaleResponse> list(String status, Long storeId, Long registerId,
                                                    Long employeeId, LocalDate businessDate,
                                                    String search, int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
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
        if (!RegisterSessionStatus.fromCode(session.getStatus()).isOpen()) {
            throw new SaleExceptions.SessionClosed(sessionId);
        }
        if (businessDate != null && !businessDate.equals(session.getBusinessDate())) {
            throw new SaleExceptions.Conflict("Sale business date does not match register session");
        }
        return session;
    }

    /**
     * Builds draft sale lines carrying only the client-provided quantities, prices,
     * discounts and cost. Taxable/tax/net/margin are intentionally left zero here and
     * are overwritten authoritatively by {@link #applyServerAmounts} after the server
     * computes them, so client tax values are never persisted as-is.
     */
    private List<SaleLine> buildRawLines(List<SaleDto.CreateSaleLineRequest> requests, OffsetDateTime createdAt) {
        return requests.stream().map(request -> new SaleLine(
                null, null, request.lineNo(), request.productId(), request.productVariantId(),
                request.productBatchId(), request.productUnitId(), request.barcode(), request.quantity(),
                request.freeQuantity(), request.unitPrice(), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), request.discountAmount(),
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                request.costAmount(), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), createdAt)).toList();
    }

    /**
     * Computes authoritative per-line amounts, totals and tax snapshots on the server
     * by resolving the tax context (rates/states) and delegating to {@link SaleCalculator}.
     */
    private SaleCalculator.Result computeAuthoritativeTotals(Long organizationId,
                                                             SaleDto.CreateSaleRequest request,
                                                             List<SaleLine> rawLines,
                                                             LocalDate saleBusinessDate) {
        Sale context = transientSaleForResolution(organizationId, request, rawLines, saleBusinessDate);
        SaleCalculator.Input input = taxContextResolver.resolve(organizationId, context);
        return saleCalculator.calculate(input);
    }

    private Sale transientSaleForResolution(Long organizationId, SaleDto.CreateSaleRequest request,
                                            List<SaleLine> rawLines, LocalDate saleBusinessDate) {
        BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        return new Sale(null, organizationId, request.storeId(), request.registerId(), request.registerSessionId(),
                null, normalize(request.saleType()), SaleStatus.DRAFT.code(), request.customerId(), request.employeeId(),
                saleBusinessDate, null, zero, zero, zero, zero, zero,
                request.currency().trim().toUpperCase(Locale.ROOT), null, request.idempotencyKey().trim(), 0L,
                null, null, rawLines);
    }

    /**
     * Replaces the client-provided (zeroed) tax fields with the authoritative,
     * server-computed gross/taxable/tax/net/margin for each line.
     */
    private List<SaleLine> applyServerAmounts(List<SaleLine> rawLines, SaleCalculator.Result calculation,
                                              OffsetDateTime createdAt) {
        Map<Integer, SaleCalculator.LineResult> byLineNo = new LinkedHashMap<>();
        for (SaleCalculator.LineResult line : calculation.lines()) {
            byLineNo.put(line.lineNo(), line);
        }
        return rawLines.stream().map(raw -> {
            SaleCalculator.LineResult computed = byLineNo.get(raw.getLineNo());
            if (computed == null) {
                throw new SaleExceptions.Conflict("Server calculation did not produce line " + raw.getLineNo());
            }
            return new SaleLine(raw.getId(), raw.getSaleId(), raw.getLineNo(), raw.getProductId(),
                    raw.getProductVariantId(), raw.getProductBatchId(), raw.getProductUnitId(), raw.getBarcode(),
                    raw.getQuantity(), raw.getFreeQuantity(), raw.getUnitPrice(), computed.grossAmount(),
                    computed.discountAmount(), computed.taxableAmount(), computed.taxAmount(), computed.netAmount(),
                    computed.costAmount(), computed.marginAmount(), createdAt);
        }).toList();
    }

    private Totals toTotals(SaleCalculator.Totals totals) {
        return new Totals(totals.subtotal(), totals.discount(), totals.tax(), totals.grandTotal());
    }

    /**
     * Cash rounding: when {@code app.sale.cash-rounding.enabled} is true, the grand total is
     * rounded to the nearest whole rupee (HALF_UP) and the difference is persisted as the
     * sale's rounding amount. The rounding adjustment is pure cash convenience — line amounts
     * and tax are untouched. When the feature is disabled the totals pass through unchanged
     * and roundingAmount stays zero.
     */
    private RoundedTotals applyCashRounding(Totals totals) {
        if (!cashRoundingEnabled) {
            return new RoundedTotals(totals, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }
        BigDecimal grandTotal = totals.grandTotal().setScale(2, RoundingMode.HALF_UP);
        BigDecimal rounded = grandTotal.setScale(0, RoundingMode.HALF_UP).setScale(2, RoundingMode.HALF_UP);
        BigDecimal roundingAmount = rounded.subtract(grandTotal);
        return new RoundedTotals(
                new Totals(totals.subtotal(), totals.discount(), totals.tax(), rounded), roundingAmount);
    }

    /**
     * Guards against silently accepting divergent client tax: when the client sends
     * per-line taxable/tax or tax snapshots, they must reconcile with the server-computed
     * authoritative totals or the request is rejected. Absent client tax is accepted since
     * the server is the source of truth.
     */
    private void reconcileClientTotals(SaleDto.CreateSaleRequest request, Totals serverTotals,
                                       List<SaleTax> serverTaxes) {
        BigDecimal clientLineTax = request.lines().stream()
                .map(SaleDto.CreateSaleLineRequest::taxAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        if (clientLineTax.signum() != 0
                && clientLineTax.compareTo(serverTotals.tax()) != 0) {
            throw new SaleExceptions.Conflict(
                    "Client-supplied tax (" + clientLineTax + ") does not reconcile with server-computed tax ("
                            + serverTotals.tax() + ")");
        }
        if (request.taxes() != null && !request.taxes().isEmpty()) {
            BigDecimal clientSnapshotTax = request.taxes().stream()
                    .map(SaleDto.TaxSnapshotRequest::taxAmount)
                    .filter(amount -> amount != null)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal serverSnapshotTax = serverTaxes.stream().map(SaleTax::taxAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
            if (clientSnapshotTax.signum() != 0 && clientSnapshotTax.compareTo(serverSnapshotTax) != 0) {
                throw new SaleExceptions.Conflict(
                        "Client-supplied tax snapshots (" + clientSnapshotTax
                                + ") do not reconcile with server-computed tax (" + serverSnapshotTax + ")");
            }
        }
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

    private void validatePaymentTotal(BigDecimal grandTotal, List<SaleDto.PaymentAllocationRequest> payments) {
        payments.forEach(payment -> {
            String status = normalize(payment.status());
            try {
                PaymentAllocationStatus.fromCode(status);
            } catch (IllegalArgumentException exception) {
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
        BigDecimal tendered = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal change = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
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

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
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

    private SaleCompletedEvent toSaleCompletedEvent(Sale sale) {
        List<SaleCompletedEvent.Line> lines = sale.getLines().stream()
                .map(line -> new SaleCompletedEvent.Line(
                        line.getLineNo(), line.getProductId(), line.getQuantity(),
                        line.getTaxableAmount(), line.getTaxAmount(), line.getNetAmount()))
                .toList();
        return new SaleCompletedEvent(
                sale.getId(), sale.getSaleNo(), sale.getOrganizationId(), sale.getStoreId(), sale.getCustomerId(),
                sale.getBusinessDate(), sale.getCurrency(), sale.getSubtotal(), sale.getDiscountAmount(),
                sale.getTaxAmount(), sale.getGrandTotal(), lines, sale.getSoldAt());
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

    private record Totals(BigDecimal subtotal, BigDecimal discount, BigDecimal tax, BigDecimal grandTotal) {}

    /** Server totals after optional cash rounding, plus the rounding amount to persist. */
    private record RoundedTotals(Totals totals, BigDecimal roundingAmount) {}

    private record PaymentSettlement(List<SalePaymentPort.PaymentAllocation> appliedAllocations,
                                     BigDecimal tenderedAmount, BigDecimal appliedAmount,
                                     BigDecimal changeAmount) {}
}
