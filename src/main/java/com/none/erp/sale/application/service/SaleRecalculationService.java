package com.none.erp.sale.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleStatus;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.sale.domain.repository.SaleTaxRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import com.none.erp.shared.domain.type.ActionType;

/**
 * Thin, single-responsibility service that recalculates a DRAFT sale authoritatively
 * on the server and persists the recomputed totals + tax snapshots.
 *
 * <p>It delegates all money math to {@link SaleCalculator} (which itself uses the
 * shared {@code GstCalculator}) and sources tax rates/states through a
 * {@link SaleTaxContextResolver} so client-supplied tax values are never trusted.
 * Persistence is org-scoped, optimistic-version-checked, and audited. Only DRAFT
 * sales may be recalculated-and-persisted; any other status is rejected with
 * {@link SaleExceptions.InvalidState}.
 */
@Service
public class SaleRecalculationService {

    private final SaleRepository saleRepository;
    private final SaleTaxRepository saleTaxRepository;
    private final SaleCalculator saleCalculator;
    private final SaleTaxContextResolver taxContextResolver;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public SaleRecalculationService(SaleRepository saleRepository,
                                    SaleTaxRepository saleTaxRepository,
                                    SaleCalculator saleCalculator,
                                    SaleTaxContextResolver taxContextResolver,
                                    AuditLogWriter auditLogWriter,
                                    ObjectMapper objectMapper) {
        this.saleRepository = saleRepository;
        this.saleTaxRepository = saleTaxRepository;
        this.saleCalculator = saleCalculator;
        this.taxContextResolver = taxContextResolver;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    /**
     * Recomputes a DRAFT sale's amounts without persisting them.
     */
    @Transactional(readOnly = true)
    public SaleCalculator.Result recalculate(Long saleId) {
        Long organizationId = requiredOrganizationId();
        Sale sale = loadDraft(saleId, organizationId);
        return recompute(organizationId, sale);
    }

    /**
     * Recomputes a DRAFT sale's totals and tax snapshots authoritatively and persists them.
     * Non-DRAFT sales are immutable and rejected.
     */
    @Transactional
    public SaleCalculator.Result recalculateAndPersist(Long saleId, Long expectedVersion) {
        Long organizationId = requiredOrganizationId();
        Sale sale = loadDraft(saleId, organizationId);
        SaleCalculator.Result result = recompute(organizationId, sale);

        Sale updated = saleRepository.updateTotals(
                        sale.getId(), organizationId,
                        result.totals().subtotal(),
                        result.totals().discount(),
                        result.totals().tax(),
                        result.totals().grandTotal(),
                        expectedVersion,
                        OffsetDateTime.now())
                .orElseThrow(() -> new SaleExceptions.VersionConflict(saleId));

        saleTaxRepository.replaceAll(updated.getId(), organizationId, result.taxes());
        auditLogWriter.write(organizationId, currentUserId(), "SALE", updated.getId(),
                ActionType.RECALCULATE.name(), toAuditJson(sale), toAuditJson(updated));
        return result;
    }

    private SaleCalculator.Result recompute(Long organizationId, Sale sale) {
        SaleCalculator.Input input = taxContextResolver.resolve(organizationId, sale);
        return saleCalculator.calculate(input);
    }

    private Sale loadDraft(Long saleId, Long organizationId) {
        Sale sale = saleRepository.findById(saleId, organizationId)
                .orElseThrow(() -> new SaleExceptions.NotFound(saleId));
        if (!SaleStatus.DRAFT.code().equals(sale.getStatus())) {
            throw new SaleExceptions.InvalidState(saleId, sale.getStatus());
        }
        return sale;
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String toAuditJson(Sale sale) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", sale.getId());
        snapshot.put("status", sale.getStatus());
        snapshot.put("subtotal", sale.getSubtotal());
        snapshot.put("discountAmount", sale.getDiscountAmount());
        snapshot.put("taxAmount", sale.getTaxAmount());
        snapshot.put("grandTotal", sale.getGrandTotal());
        snapshot.put("version", sale.getVersion());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize sale recalculation snapshot", exception);
        }
    }
}
