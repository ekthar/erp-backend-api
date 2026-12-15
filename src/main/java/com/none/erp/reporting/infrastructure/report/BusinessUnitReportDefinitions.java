package com.none.erp.reporting.infrastructure.report;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.SortDirection;
import com.none.erp.report.domain.TimeBucketGranularity;

import java.util.List;

/**
 * Canonical business-unit report configurations, mirroring the
 * {@code PlanReportCatalog} factory pattern ("configuration, not code"). Lives in the
 * reporting module because PlanReportCatalog itself is report-engine owned and the
 * business-unit feature is additive; the definitions validate and run through the
 * identical execution path (whitelisted dimensions/measures of the
 * {@code sales_by_business_unit} provider).
 */
public final class BusinessUnitReportDefinitions {

    private BusinessUnitReportDefinitions() {
    }

    /** Sales: monthly net/gross/tax totals and sale counts per business unit. */
    public static ReportDefinition monthlySalesByBusinessUnit() {
        return ReportDefinition.builder(SalesByBusinessUnitProvider.LOGICAL_NAME)
                .dimension("business_unit_id")
                .timeBucket(TimeBucketGranularity.MONTH)
                .measure("gross_amount", Aggregation.SUM)
                .measure("discount_amount", Aggregation.SUM)
                .measure("tax_amount", Aggregation.SUM)
                .measure("net_amount", Aggregation.SUM)
                .measure("sale_count", Aggregation.SUM)
                .sort("sum_net_amount", SortDirection.DESC)
                .build();
    }

    /** All canonical business-unit report configurations. */
    public static List<ReportDefinition> all() {
        return List.of(monthlySalesByBusinessUnit());
    }
}
