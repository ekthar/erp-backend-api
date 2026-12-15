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
 * Payment-method breakdown report over the
 * {@code reporting_payment_method_breakdown} read-model (EPIC-F). String
 * identifiers only.
 */
@Component
public class PaymentMethodProvider implements ReportDataSourceProvider {

    static final String TABLE = "reporting_payment_method_breakdown";

    private final FieldCatalog catalog = FieldCatalog.builder(TABLE, "organization_id")
            .timeBucketField("business_date")
            .dimension("business_date", "business_date", LocalDate.class)
            .dimension("store_id", "store_id", Long.class)
            .dimension("payment_method", "payment_method", String.class)
            .measure(new MeasureField("transaction_count", "transaction_count", Long.class,
                    Set.of(Aggregation.SUM, Aggregation.COUNT)))
            .measure(new MeasureField("amount", "amount", BigDecimal.class,
                    Set.of(Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX)))
            .build();

    @Override
    public String logicalName() {
        return "payment_method_breakdown";
    }

    @Override
    public FieldCatalog catalog() {
        return catalog;
    }
}
