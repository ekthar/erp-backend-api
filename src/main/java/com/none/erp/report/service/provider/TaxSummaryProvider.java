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
 * Tax summary report over the {@code reporting_tax_summary} read-model (EPIC-F).
 * String identifiers only.
 */
@Component
public class TaxSummaryProvider implements ReportDataSourceProvider {

    static final String TABLE = "reporting_tax_summary";

    private static final Set<Aggregation> AMOUNT_AGGS =
            Set.of(Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX);

    private final FieldCatalog catalog = FieldCatalog.builder(TABLE, "organization_id")
            .timeBucketField("business_date")
            .dimension("business_date", "business_date", LocalDate.class)
            .dimension("store_id", "store_id", Long.class)
            .measure(new MeasureField("taxable_amount", "taxable_amount", BigDecimal.class, AMOUNT_AGGS))
            .measure(new MeasureField("tax_amount", "tax_amount", BigDecimal.class, AMOUNT_AGGS))
            .measure(new MeasureField("document_count", "document_count", Long.class,
                    Set.of(Aggregation.SUM, Aggregation.COUNT)))
            .build();

    @Override
    public String logicalName() {
        return "tax_summary";
    }

    @Override
    public FieldCatalog catalog() {
        return catalog;
    }
}
