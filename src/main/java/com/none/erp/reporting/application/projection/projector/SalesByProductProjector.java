package com.none.erp.reporting.application.projection.projector;

import com.none.erp.reporting.application.projection.ReadModelProjector;
import com.none.erp.reporting.application.projection.ReadModelUpsertSupport;
import com.none.erp.reporting.application.projection.ReportingEventEnvelope;
import com.none.erp.reporting.application.projection.ReportingOutboxEventMapper;
import com.none.erp.reporting.application.projection.SaleCompletedReadModel;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;
import org.springframework.stereotype.Component;

/**
 * Projects {@code SALE_COMPLETED} line items into {@code reporting_sales_by_product}, keyed by
 * (org, store, business_date, product, unit). Each line accumulates quantity plus the
 * net/tax/cost/margin measures, so repeated products on the same day roll up into one row.
 */
@Component
public class SalesByProductProjector implements ReadModelProjector {

    public static final String PROJECTION_NAME = "reporting_sales_by_product";

    private final ReportingReadModelRepository repository;

    public SalesByProductProjector(ReportingReadModelRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean supports(String eventType) {
        return ReportingOutboxEventMapper.SALE_COMPLETED.equals(eventType);
    }

    @Override
    public void apply(ReportingEventEnvelope envelope) {
        SaleCompletedReadModel sale = envelope.payloadAs(SaleCompletedReadModel.class);
        if (sale == null || sale.businessDate() == null || sale.lines() == null) {
            return;
        }
        for (SaleCompletedReadModel.Line line : sale.lines()) {
            if (line.productId() == null) {
                continue;
            }
            repository.accumulateSalesByProduct(
                    envelope.organizationId(),
                    sale.storeId(),
                    sale.businessDate(),
                    line.productId(),
                    line.productUnitId(),
                    ReadModelUpsertSupport.quantity(line.quantity()),
                    ReadModelUpsertSupport.money(line.netAmount()),
                    ReadModelUpsertSupport.money(line.taxAmount()),
                    ReadModelUpsertSupport.money(line.costAmount()),
                    ReadModelUpsertSupport.money(line.marginAmount())
            );
        }
    }

    @Override
    public String projectionName() {
        return PROJECTION_NAME;
    }

    @Override
    public void clear(Long organizationId) {
        repository.clearSalesByProduct(organizationId);
    }
}
