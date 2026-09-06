package com.none.erp.reporting.infrastructure.report;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.catalog.FieldCatalog;
import com.none.erp.report.domain.catalog.MeasureField;
import com.none.erp.report.service.ReportDataSourceProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

/**
 * Sales-by-business-unit report source over the {@code reporting_sales_by_business_unit}
 * view (V567) — the reporting-owned {@code reporting_daily_sales_summary} projection
 * LEFT JOINed to {@code stores.business_unit_id}, so the single-table report engine can
 * aggregate per business unit WITHOUT any change to the SALE_COMPLETED event payload or
 * the projector (the payload carries store_id only).
 *
 * <p>Rows whose store has no business unit appear with a NULL {@code business_unit_id}
 * (an "unassigned" bucket), so per-unit aggregation never loses unassigned-store sales.
 * Follows the {@code SalesDailyProvider} / {@code CounterShiftReportProvider} pattern:
 * string table/column identifiers only, no compile dependency on projection classes.
 * Spring list-injection registers it in the {@code ReportDataSourceRegistry} under the
 * logical name {@code sales_by_business_unit} — zero engine changes.
 */
@Component
public class SalesByBusinessUnitProvider implements ReportDataSourceProvider {

    static final String TABLE = "reporting_sales_by_business_unit";

    /** Registry key — mirrors the logical-name convention of the other providers. */
    public static final String LOGICAL_NAME = "sales_by_business_unit";

    private static final Set<Aggregation> MONEY = Set.of(
            Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX);

    private final FieldCatalog catalog = FieldCatalog.builder(TABLE, "organization_id")
            .timeBucketField("business_date")
            .dimension("business_date", "business_date", LocalDate.class)
            .dimension("business_unit_id", "business_unit_id", Long.class)
            .dimension("store_id", "store_id", Long.class)
            .dimension("currency", "currency", String.class)
            .measure(new MeasureField("sale_count", "sale_count", Long.class,
                    Set.of(Aggregation.SUM, Aggregation.COUNT)))
            .measure(new MeasureField("gross_amount", "gross_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("discount_amount", "discount_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("tax_amount", "tax_amount", BigDecimal.class, MONEY))
            .measure(new MeasureField("net_amount", "net_amount", BigDecimal.class, MONEY))
            .build();

    @Override
    public String logicalName() {
        return LOGICAL_NAME;
    }

    @Override
    public FieldCatalog catalog() {
        return catalog;
    }
}
