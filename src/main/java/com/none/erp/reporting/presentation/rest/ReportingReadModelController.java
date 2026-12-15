package com.none.erp.reporting.presentation.rest;

import com.none.erp.reporting.application.dto.ReportingReadModelDto;
import com.none.erp.reporting.application.service.ReadModelQueryService;
import com.none.erp.reporting.application.service.ReadModelRebuildService;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Read endpoints backed purely by the event-fed reporting read models. These are ADDITIVE to
 * the existing {@code /api/v1/reports/dashboard} endpoint, which is intentionally left intact
 * (switch-over to these read models is deferred to EPIC-G). Every endpoint is org-scoped,
 * paginated, Jakarta-validated, and secured with {@code reports:read}. The query path touches
 * ONLY reporting-owned tables.
 */
@RestController
@RequestMapping("/api/v1/reports/read")
@Validated
public class ReportingReadModelController {

    private final ReadModelQueryService queryService;
    private final ReadModelRebuildService rebuildService;

    public ReportingReadModelController(ReadModelQueryService queryService, ReadModelRebuildService rebuildService) {
        this.queryService = queryService;
        this.rebuildService = rebuildService;
    }

    @GetMapping("/daily-sales")
    @PreAuthorize("hasAuthority('reports:read')")
    public List<ReportingReadModelDto.DailySalesRow> dailySales(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return queryService.dailySales(from, to, page, size);
    }

    @GetMapping("/sales-by-product")
    @PreAuthorize("hasAuthority('reports:read')")
    public List<ReportingReadModelDto.SalesByProductRow> salesByProduct(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return queryService.salesByProduct(from, to, page, size);
    }

    @GetMapping("/payment-methods")
    @PreAuthorize("hasAuthority('reports:read')")
    public List<ReportingReadModelDto.PaymentMethodRow> paymentMethods(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return queryService.paymentMethods(from, to, page, size);
    }

    @GetMapping("/tax-summary")
    @PreAuthorize("hasAuthority('reports:read')")
    public List<ReportingReadModelDto.TaxSummaryRow> taxSummary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return queryService.taxSummary(from, to, page, size);
    }

    @GetMapping("/inventory-valuation")
    @PreAuthorize("hasAuthority('reports:read')")
    public List<ReportingReadModelDto.InventoryValuationRow> inventoryValuation(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return queryService.inventoryValuation(from, to, page, size);
    }

    /**
     * Idempotent rebuild of the calling tenant's read models via outbox replay. A superadmin may
     * target another org explicitly; a regular user rebuilds their own org. Reuses the
     * {@code reports:read} scope (documented in the V521 migration header).
     *
     * @return a small summary of the replay (org + events replayed).
     */
    @PostMapping("/rebuild")
    @PreAuthorize("hasAuthority('reports:read')")
    public Map<String, Object> rebuild(@RequestParam(required = false) Long organizationId) {
        Long target = CurrentUserContext.resolveWriteOrganizationId(organizationId);
        int replayed = rebuildService.rebuild(target);
        return Map.of("organizationId", target, "eventsReplayed", replayed);
    }
}
