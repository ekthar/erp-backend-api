package com.none.erp.reporting.application.projection.projector;

import com.none.erp.reporting.application.projection.ReadModelProjector;
import com.none.erp.reporting.application.projection.ReadModelUpsertSupport;
import com.none.erp.reporting.application.projection.ReportingEventEnvelope;
import com.none.erp.reporting.application.projection.ReportingOutboxEventMapper;
import com.none.erp.reporting.application.projection.SaleCompletedReadModel;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;
import org.springframework.stereotype.Component;

/**
 * Projects {@code SALE_COMPLETED} into {@code reporting_daily_sales_summary}, keyed by
 * (org, store, business_date, currency). Adds one to the sale count and accumulates the
 * gross/discount/tax/net measures, so multiple sales on the same day roll up into one row.
 * Idempotency is provided by the projection cursor plus the natural-key upsert.
 */
@Component
public class DailySalesSummaryProjector implements ReadModelProjector {

    public static final String PROJECTION_NAME = "reporting_daily_sales_summary";

    private final ReportingReadModelRepository repository;

    public DailySalesSummaryProjector(ReportingReadModelRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean supports(String eventType) {
        return ReportingOutboxEventMapper.SALE_COMPLETED.equals(eventType);
    }

    @Override
    public void apply(ReportingEventEnvelope envelope) {
        SaleCompletedReadModel sale = envelope.payloadAs(SaleCompletedReadModel.class);
        if (sale == null || sale.businessDate() == null) {
            return;
        }
        // Column semantics for reporting_daily_sales_summary (intended, self-consistent):
        //   gross_amount = subtotal    -> the pre-discount, pre-tax list value of the sale
        //   discount_amount = discount -> total discount applied
        //   tax_amount = tax           -> total tax charged
        //   net_amount = grandTotal    -> the NET PAYABLE (subtotal - discount + tax), i.e. what
        //                                 the customer actually owes/pays.
        // "net" here means net-payable (the settled total), NOT net-of-tax. gross->net therefore
        // reads as list-value -> amount-due, which is the reporting semantics these read models
        // expose. The identity gross - discount + tax = net is preserved by the source event.
        repository.accumulateDailySales(
                envelope.organizationId(),
                sale.storeId(),
                sale.businessDate(),
                sale.currency(),
                1L,
                ReadModelUpsertSupport.money(sale.subtotal()),
                ReadModelUpsertSupport.money(sale.discountAmount()),
                ReadModelUpsertSupport.money(sale.taxAmount()),
                ReadModelUpsertSupport.money(sale.grandTotal())
        );
    }

    @Override
    public String projectionName() {
        return PROJECTION_NAME;
    }

    @Override
    public void clear(Long organizationId) {
        repository.clearDailySales(organizationId);
    }
}
