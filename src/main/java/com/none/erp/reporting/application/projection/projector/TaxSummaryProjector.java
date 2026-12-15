package com.none.erp.reporting.application.projection.projector;

import com.none.erp.reporting.application.projection.ReadModelProjector;
import com.none.erp.reporting.application.projection.ReadModelUpsertSupport;
import com.none.erp.reporting.application.projection.ReportingEventEnvelope;
import com.none.erp.reporting.application.projection.ReportingOutboxEventMapper;
import com.none.erp.reporting.application.projection.SaleCompletedReadModel;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;
import org.springframework.stereotype.Component;

/**
 * Projects {@code SALE_COMPLETED} into {@code reporting_tax_summary}, keyed by
 * (org, store, business_date). Accumulates taxable (sale subtotal) and tax amounts, and counts
 * one document per completed sale. When dedicated tax-document events land later, they can feed
 * the same table via an additional projector without changing this one.
 */
@Component
public class TaxSummaryProjector implements ReadModelProjector {

    public static final String PROJECTION_NAME = "reporting_tax_summary";

    private final ReportingReadModelRepository repository;

    public TaxSummaryProjector(ReportingReadModelRepository repository) {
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
        repository.accumulateTaxSummary(
                envelope.organizationId(),
                sale.storeId(),
                sale.businessDate(),
                ReadModelUpsertSupport.money(sale.subtotal()),
                ReadModelUpsertSupport.money(sale.taxAmount()),
                1L
        );
    }

    @Override
    public String projectionName() {
        return PROJECTION_NAME;
    }

    @Override
    public void clear(Long organizationId) {
        repository.clearTaxSummary(organizationId);
    }
}
