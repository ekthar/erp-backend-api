package com.none.erp.report.service.provider;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.catalog.FieldCatalog;
import com.none.erp.report.domain.catalog.MeasureField;
import com.none.erp.report.service.ReportDataSourceProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

/**
 * Daily sales summary report over the {@code reporting_daily_sales_summary}
 * read-model (EPIC-F). All table/column names are string identifiers; this
 * provider has no compile dependency on EPIC-F classes.
 */
@Component
public class SalesDailyProvider implements ReportDataSourceProvider {

    static final String TABLE = "reporting_daily_sales_summary";

    private final FieldCatalog catalog = FieldCatalog.builder(TABLE, "organization_id")
            .timeBucketField("business_date")
            .dimension("business_date", "business_date", LocalDate.class)
            .dimension("store_id", "store_id", Long.class)
            .dimension("currency", "currency", String.class)
            .measure(new MeasureField("sale_count", "sale_count", Long.class,
                    Set.of(Aggregation.SUM, Aggregation.COUNT)))
            .measure(new MeasureField("gross_amount", "gross_amount", BigDecimal.class,
                    Set.of(Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX)))
            .measure(new MeasureField("discount_amount", "discount_amount", BigDecimal.class,
                    Set.of(Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX)))
            .measure(new MeasureField("tax_amount", "tax_amount", BigDecimal.class,
                    Set.of(Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX)))
            .measure(new MeasureField("net_amount", "net_amount", BigDecimal.class,
                    Set.of(Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX)))
            .build();

    @Override
    public String logicalName() {
        return "sales_daily";
    }

    @Override
    public FieldCatalog catalog() {
        return catalog;
    }
}
