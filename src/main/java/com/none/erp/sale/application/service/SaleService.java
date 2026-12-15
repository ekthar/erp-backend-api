package com.none.erp.sale.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleLine;
import com.none.erp.sale.domain.model.SaleStatus;
import com.none.erp.sale.domain.model.SaleTax;
import com.none.erp.shared.domain.status.StatusTransitions;
import com.none.erp.sale.domain.repository.SaleNumberRepository;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.sale.domain.repository.SaleTaxRepository;
import com.none.erp.shared.application.dto.PageResponse;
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

/**
 * Thin public entry point for the sale module: owns draft creation (idempotency,
 * server-authoritative totals, numbering) plus read/void/recalculate use cases, and
 * delegates the rest to single-responsibility collaborators:
 * <ul>
 *   <li>{@link SaleValidationService} — session/line/price/payment validations and client
 *       total reconciliation</li>
 *   <li>{@link SaleStockService} — stock reserve/release/consume movements</li>
 *   <li>{@link SaleCompletionService} — payment capture and the checkout finalization side
 *       effects (status transition, outbox, domain event, audit)</li>
 *   <li>{@link SaleRecalculationService} — recalculation and persistence of draft totals</li>
 * </ul>
 * Method signatures are the module's stable public API; controllers and facades depend only
 * on this class.
 */
@Service
public class SaleService {

    private final SaleRepository saleRepository;
    private final SaleTaxRepository saleTaxRepository;
    private final SaleNumberRepository saleNumberRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final SaleCalculator saleCalculator;
    private final SaleTaxContextResolver taxContextResolver;
    private final SaleRecalculationService recalculationService;
    private final SaleValidationService validationService;
    private final SaleStockService stockService;
    private final SaleCompletionService completionService;
    private final ObjectProvider<SalePricingSnapshotWriter> pricingSnapshotWriterProvider;
    private final com.none.erp.licensing.contract.LicensingContract licensingContract;
    private final boolean cashRoundingEnabled;

    /** Production constructor: the licensing subscription gate is enforced at draft creation. */
    @org.springframework.beans.factory.annotation.Autowired
    public SaleService(SaleRepository saleRepository,
                       SaleTaxRepository saleTaxRepository,
                       SaleNumberRepository saleNumberRepository,
                       AuditLogWriter auditLogWriter,
                       ObjectMapper objectMapper,
                       SaleCalculator saleCalculator,
                       SaleTaxContextResolver taxContextResolver,
                       SaleRecalculationService recalculationService,
                       SaleValidationService validationService,
                       SaleStockService stockService,
                       SaleCompletionService completionService,
                       ObjectProvider<SalePricingSnapshotWriter> pricingSnapshotWriterProvider,
                       com.none.erp.licensing.contract.LicensingContract licensingContract,
                       @org.springframework.beans.factory.annotation.Value(
                               "${app.sale.cash-rounding.enabled:false}") boolean cashRoundingEnabled) {
        this.saleRepository = saleRepository;
        this.saleTaxRepository = saleTaxRepository;
        this.saleNumberRepository = saleNumberRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
        this.saleCalculator = saleCalculator;
        this.taxContextResolver = taxContextResolver;
        this.recalculationService = recalculationService;
        this.validationService = validationService;
        this.stockService = stockService;
        this.completionService = completionService;
        this.pricingSnapshotWriterProvider = pricingSnapshotWriterProvider;
        this.licensingContract = licensingContract;
        this.cashRoundingEnabled = cashRoundingEnabled;
    }

    /** Legacy constructor kept for existing tests: the licensing gate is a no-op pass-through. */
    public SaleService(SaleRepository saleRepository,
                       SaleTaxRepository saleTaxRepository,
                       SaleNumberRepository saleNumberRepository,
                       AuditLogWriter auditLogWriter,
                       ObjectMapper objectMapper,
                       SaleCalculator saleCalculator,
                       SaleTaxContextResolver taxContextResolver,
                       SaleRecalculationService recalculationService,
                       SaleValidationService validationService,
                       SaleStockService stockService,
                       SaleCompletionService completionService,
                       ObjectProvider<SalePricingSnapshotWriter> pricingSnapshotWriterProvider,
                       boolean cashRoundingEnabled) {
        this(saleRepository, saleTaxRepository, saleNumberRepository, auditLogWriter, objectMapper,
                saleCalculator, taxContextResolver, recalculationService, validationService, stockService,
                completionService, pricingSnapshotWriterProvider, NO_OP_LICENSING_CONTRACT, cashRoundingEnabled);
    }

    private static final com.none.erp.licensing.contract.LicensingContract NO_OP_LICENSING_CONTRACT =
            new com.none.erp.licensing.contract.LicensingContract() {
                @Override
                public void assertWithinQuota(Long organizationId, String featureKey, long currentUsage) {
                }

                @Override
                public void assertSubscriptionAllowsTransactions(Long organizationId) {
                }
            };

    /**
     * Recalculates and persists authoritative totals/taxes for a DRAFT sale, then returns
     * the refreshed sale. Delegates the org-scoped, version-checked, audited persistence to
     * {@link SaleRecalculationService} and only maps the response here.
     */
    @Transactional
    public SaleDto.SaleResponse recalculate(Long id, Long expectedVersion) {
        Long organizationId = requiredOrganizationId();
        recalculationService.recalculateAndPersist(id, expectedVersion);
        return SaleResponseMapper.toResponse(getSale(id, organizationId));
    }

    @Transactional
    public SaleDto.SaleResponse create(SaleDto.CreateSaleRequest request) {
        Long organizationId = requiredOrganizationId();
        licensingContract.assertSubscriptionAllowsTransactions(organizationId);
        saleRepository.lockIdempotencyKey(organizationId, request.idempotencyKey().trim());
        Sale existing = saleRepository.findByIdempotencyKey(request.idempotencyKey().trim(), organizationId)
                .orElse(null);
        if (existing != null) {
            return SaleResponseMapper.toResponse(existing);
        }

        RegisterSession session = validationService.validateSession(
                request.storeId(), request.registerId(), request.registerSessionId(), request.businessDate());
        OffsetDateTime now = OffsetDateTime.now();
        LocalDate saleBusinessDate = request.businessDate() == null ? session.getBusinessDate() : request.businessDate();

        List<SaleLine> rawLines = buildRawLines(request.lines(), now);
        validationService.validateLineReferences(rawLines, organizationId);
        validationService.validateDraftPrices(request, organizationId);

        SaleCalculator.Result calculation = computeAuthoritativeTotals(
                organizationId, request, rawLines, saleBusinessDate);
        List<SaleLine> lines = applyServerAmounts(rawLines, calculation, now);
        List<SaleTax> taxes = calculation.taxes();
        RoundedTotals roundedTotals = applyCashRounding(toTotals(calculation.totals()));
        Totals totals = roundedTotals.totals();
        validationService.reconcileClientTotals(request, totals.tax(), taxes);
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
        stockService.reserveDraft(session, lines);
        auditLogWriter.write(organizationId, currentUserId(), "SALE", saved.getId(), ActionType.CREATE.name(), null,
                SaleEventMapper.toAuditJson(saved, objectMapper));
        return SaleResponseMapper.toResponse(saved);
    }

    @Transactional
    public SaleDto.CompletionResponse complete(Long id, SaleDto.CompletionRequest request) {
        return completionService.complete(id, request);
    }

    @Transactional
    public SaleDto.SaleResponse voidSale(Long id, SaleDto.VoidRequest request) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        Sale sale = saleRepository.findById(id, organizationId).orElseThrow(() -> new SaleExceptions.NotFound(id));
        SaleStatus currentStatus = SaleStatus.fromCode(sale.getStatus());
        if (currentStatus == SaleStatus.VOIDED) {
            return SaleResponseMapper.toResponse(sale);
        }
        StatusTransitions.require(currentStatus, SaleStatus.VOIDED,
                () -> new SaleExceptions.InvalidState(id, sale.getStatus()));

        RegisterSession session = validationService.validateSession(sale.getStoreId(), sale.getRegisterId(),
                sale.getRegisterSessionId(), sale.getBusinessDate());
        stockService.releaseDraft(session, sale.getLines());

        Sale voided = saleRepository.updateStatus(
                        sale.getId(), organizationId, SaleStatus.VOIDED.code(), request.expectedVersion(), OffsetDateTime.now())
                .orElseThrow(() -> new SaleExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, userId, "SALE", id, ActionType.VOID.name(),
                SaleEventMapper.toAuditJson(sale, objectMapper), SaleEventMapper.toAuditJson(voided, objectMapper));
        return SaleResponseMapper.toResponse(voided);
    }

    @Transactional(readOnly = true)
    public SaleDto.SaleResponse get(Long id) {
        return SaleResponseMapper.toResponse(getSale(id, effectiveOrganizationId()));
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
                .stream().map(SaleResponseMapper::toResponse).toList();
        long total = saleRepository.count(organizationId, normalizeOptional(status), storeId, registerId,
                employeeId, businessDate, search);
        return PageResponse.of(content, page, size, total);
    }

    /**
     * Keyset (cursor) variant of {@link #list}: when the caller supplies {@code afterId},
     * rows are fetched with {@code id < afterId} ordered by {@code id DESC} (no OFFSET, no
     * COUNT). The existing page/size path is untouched. Cursor-mode responses keep the
     * {@link PageResponse} shape but carry {@code totalElements = -1} (and therefore
     * {@code totalPages = 0}) — a documented sentinel meaning "unknown totals".
     */
    @Transactional(readOnly = true)
    public PageResponse<SaleDto.SaleResponse> list(String status, Long storeId, Long registerId,
                                                    Long employeeId, LocalDate businessDate,
                                                    String search, Long afterId, int size) {
        PageRequestValidator.validate(0, size);
        Long organizationId = effectiveOrganizationId();
        List<SaleDto.SaleResponse> content = saleRepository
                .findAllAfter(organizationId, normalizeOptional(status), storeId, registerId, employeeId,
                        businessDate, search, afterId, size)
                .stream().map(SaleResponseMapper::toResponse).toList();
        return PageResponse.of(content, 0, size, -1);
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

    private record Totals(BigDecimal subtotal, BigDecimal discount, BigDecimal tax, BigDecimal grandTotal) {}

    /** Server totals after optional cash rounding, plus the rounding amount to persist. */
    private record RoundedTotals(Totals totals, BigDecimal roundingAmount) {}
}
