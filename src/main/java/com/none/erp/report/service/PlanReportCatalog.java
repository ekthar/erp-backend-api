package com.none.erp.report.service;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.SortDirection;
import com.none.erp.report.domain.TimeBucketGranularity;

import java.util.List;

/**
 * The Plan EPIC-15 sales / inventory / financial reports expressed as report
 * ENGINE CONFIGURATIONS over the seeded providers - proving the
 * "configuration, not code" thesis: none of these is a bespoke endpoint or
 * hand-written query. Each is a plain {@link ReportDefinition} built from the same
 * whitelisted dimensions/measures any client could request, so they validate and
 * run through the identical execution path.
 *
 * <p>These are exposed as canonical, reusable definitions (used by tests and
 * available for seeding as ORG_SHARED saved definitions per tenant). Adding a new
 * canonical report is adding a factory method here - still configuration.
 */
public final class PlanReportCatalog {

    private PlanReportCatalog() {
    }

    /** Sales: monthly net/gross/tax totals and sale counts per store. */
    public static ReportDefinition monthlySalesByStore() {
        return ReportDefinition.builder("sales_daily")
                .dimension("store_id")
                .timeBucket(TimeBucketGranularity.MONTH)
                .measure("gross_amount", Aggregation.SUM)
                .measure("discount_amount", Aggregation.SUM)
                .measure("tax_amount", Aggregation.SUM)
                .measure("net_amount", Aggregation.SUM)
                .measure("sale_count", Aggregation.SUM)
                .sort("sum_net_amount", SortDirection.DESC)
                .build();
    }

    /** Inventory: net quantity and valuation movement per product per store. */
    public static ReportDefinition inventoryValuationByProduct() {
        return ReportDefinition.builder("inventory_valuation")
                .dimension("store_id")
                .dimension("product_id")
                .measure("quantity_delta", Aggregation.SUM)
                .measure("valuation_delta", Aggregation.SUM)
                .sort("sum_valuation_delta", SortDirection.DESC)
                .build();
    }

    /** Financial: monthly taxable base and tax due (the tax-summary read model). */
    public static ReportDefinition monthlyTaxSummary() {
        return ReportDefinition.builder("tax_summary")
                .dimension("store_id")
                .timeBucket(TimeBucketGranularity.MONTH)
                .measure("taxable_amount", Aggregation.SUM)
                .measure("tax_amount", Aggregation.SUM)
                .measure("document_count", Aggregation.SUM)
                .build();
    }

    /** Counter shift: per-register-session cash/tender breakdown for a business day. */
    public static ReportDefinition counterShiftReport() {
        return ReportDefinition.builder("counter_shift")
                .dimension("store_id")
                .dimension("register_id")
                .dimension("session_id")
                .dimension("shift_name")
                .measure("cash_sale_amount", Aggregation.SUM)
                .measure("card_sale_amount", Aggregation.SUM)
                .measure("upi_amount", Aggregation.SUM)
                .measure("card_amount", Aggregation.SUM)
                .measure("coupon_amount", Aggregation.SUM)
                .measure("redeem_amount", Aggregation.SUM)
                .measure("credit_amount", Aggregation.SUM)
                .measure("sales_return_amount", Aggregation.SUM)
                .measure("refund_amount", Aggregation.SUM)
                .measure("cash_balance", Aggregation.SUM)
                .measure("closing_physical_cash", Aggregation.SUM)
                .measure("closing_system_cash", Aggregation.SUM)
                .measure("grand_total", Aggregation.SUM)
                .sort("sum_grand_total", SortDirection.DESC)
                .build();
    }

    /** All canonical report configurations. */
    public static List<ReportDefinition> all() {
        return List.of(monthlySalesByStore(), inventoryValuationByProduct(), monthlyTaxSummary(), counterShiftReport());
    }
}
