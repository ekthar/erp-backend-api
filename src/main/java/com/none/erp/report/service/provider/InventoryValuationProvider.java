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
 * Inventory valuation movement report over the
 * {@code reporting_inventory_valuation_snapshot} read-model (EPIC-F). String
 * identifiers only.
 */
@Component
public class InventoryValuationProvider implements ReportDataSourceProvider {

    static final String TABLE = "reporting_inventory_valuation_snapshot";

    private static final Set<Aggregation> DELTA_AGGS =
            Set.of(Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX);

    private final FieldCatalog catalog = FieldCatalog.builder(TABLE, "organization_id")
            .timeBucketField("business_date")
            .dimension("business_date", "business_date", LocalDate.class)
            .dimension("store_id", "store_id", Long.class)
            .dimension("product_id", "product_id", Long.class)
            .measure(new MeasureField("quantity_delta", "quantity_delta", BigDecimal.class, DELTA_AGGS))
            .measure(new MeasureField("valuation_delta", "valuation_delta", BigDecimal.class, DELTA_AGGS))
            .build();

    @Override
    public String logicalName() {
        return "inventory_valuation";
    }

    @Override
    public FieldCatalog catalog() {
        return catalog;
    }
}
