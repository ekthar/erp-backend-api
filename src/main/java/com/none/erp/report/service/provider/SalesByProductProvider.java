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
 * Sales broken down by product over the {@code reporting_sales_by_product}
 * read-model (EPIC-F). String identifiers only; no EPIC-F class dependency.
 */
@Component
public class SalesByProductProvider implements ReportDataSourceProvider {

    static final String TABLE = "reporting_sales_by_product";

    private static final Set<Aggregation> AMOUNT_AGGS =
            Set.of(Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX);

    private final FieldCatalog catalog = FieldCatalog.builder(TABLE, "organization_id")
            .timeBucketField("business_date")
            .dimension("business_date", "business_date", LocalDate.class)
            .dimension("store_id", "store_id", Long.class)
            .dimension("product_id", "product_id", Long.class)
            .dimension("product_unit_id", "product_unit_id", Long.class)
            .measure(new MeasureField("quantity", "quantity", BigDecimal.class, AMOUNT_AGGS))
            .measure(new MeasureField("net_amount", "net_amount", BigDecimal.class, AMOUNT_AGGS))
            .measure(new MeasureField("tax_amount", "tax_amount", BigDecimal.class, AMOUNT_AGGS))
            .measure(new MeasureField("cost_amount", "cost_amount", BigDecimal.class, AMOUNT_AGGS))
            .measure(new MeasureField("margin_amount", "margin_amount", BigDecimal.class, AMOUNT_AGGS))
            .build();

    @Override
    public String logicalName() {
        return "sales_by_product";
    }

    @Override
    public FieldCatalog catalog() {
        return catalog;
    }
}
