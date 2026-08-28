package com.none.erp.reporting.application.service;

import com.none.erp.reporting.application.dto.ReportingReadModelDto;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Org-scoped, paginated query service for the event-fed reporting read models.
 *
 * <p>BOUNDARY: every read here goes through {@link ReportingReadModelRepository}, which touches
 * ONLY {@code reporting_*} tables. This service performs ZERO operational cross-reads, which is
 * the whole point of EPIC-F: the read path is served purely from reporting-owned projections.</p>
 *
 * <p>ORG SCOPING mirrors the existing reporting/sale services: a superadmin gets a null effective
 * org (cross-tenant read, no org filter); a regular user is scoped to their authenticated org; a
 * non-superadmin with no org triggers {@link MissingOrganizationContextException}.</p>
 */
@Service
public class ReadModelQueryService {

    static final int MAX_PAGE_SIZE = 200;

    private final ReportingReadModelRepository repository;

    public ReadModelQueryService(ReportingReadModelRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ReportingReadModelDto.DailySalesRow> dailySales(LocalDate from, LocalDate to, int page, int size) {
        validate(from, to, page, size);
        return repository.findDailySales(effectiveOrganizationId(), from, to, offset(page, size), size);
    }

    @Transactional(readOnly = true)
    public List<ReportingReadModelDto.SalesByProductRow> salesByProduct(LocalDate from, LocalDate to, int page, int size) {
        validate(from, to, page, size);
        return repository.findSalesByProduct(effectiveOrganizationId(), from, to, offset(page, size), size);
    }

    @Transactional(readOnly = true)
    public List<ReportingReadModelDto.TaxSummaryRow> taxSummary(LocalDate from, LocalDate to, int page, int size) {
        validate(from, to, page, size);
        return repository.findTaxSummary(effectiveOrganizationId(), from, to, offset(page, size), size);
    }

    @Transactional(readOnly = true)
    public List<ReportingReadModelDto.PaymentMethodRow> paymentMethods(LocalDate from, LocalDate to, int page, int size) {
        validate(from, to, page, size);
        return repository.findPaymentMethods(effectiveOrganizationId(), from, to, offset(page, size), size);
    }

    @Transactional(readOnly = true)
    public List<ReportingReadModelDto.InventoryValuationRow> inventoryValuation(LocalDate from, LocalDate to, int page, int size) {
        validate(from, to, page, size);
        return repository.findInventoryValuation(effectiveOrganizationId(), from, to, offset(page, size), size);
    }

    private void validate(LocalDate from, LocalDate to, int page, int size) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new IllegalArgumentException("Report dates must be present and ordered");
        }
        if (page < 0 || size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page must be >= 0 and size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private int offset(int page, int size) {
        return page * size;
    }

    /**
     * Returns the effective organization: null for a superadmin (cross-tenant read). A
     * non-superadmin without an organization context cannot read scoped data.
     */
    private Long effectiveOrganizationId() {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        if (organizationId == null && !CurrentUserContext.isSuperAdmin()) {
            throw new MissingOrganizationContextException();
        }
        return organizationId;
    }
}
