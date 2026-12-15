package com.none.erp.reporting.application.projection.projector;

import com.none.erp.reporting.application.projection.InventoryMovementReadModel;
import com.none.erp.reporting.application.projection.ReadModelProjector;
import com.none.erp.reporting.application.projection.ReadModelUpsertSupport;
import com.none.erp.reporting.application.projection.ReportingEventEnvelope;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;
import org.springframework.stereotype.Component;

/**
 * Projects inventory movement events into {@code reporting_inventory_valuation_snapshot},
 * keyed by (org, store, business_date, product), accumulating quantity and valuation deltas.
 *
 * <p>EPIC-D ACTIVATION: this projector handles the EPIC-D {@code InventoryAdjusted},
 * {@code InventoryTransferred} and {@code PurchaseReceived} event types. On THIS base those
 * events are NOT emitted, so the projector is inert (the mapper never produces an
 * {@link InventoryMovementReadModel} payload today and {@link #apply} no-ops). It activates on
 * EPIC-D merge with no framework or projector change; only the mapper gains payload parsing.</p>
 */
@Component
public class InventoryValuationProjector implements ReadModelProjector {

    public static final String PROJECTION_NAME = "reporting_inventory_valuation_snapshot";
    public static final String INVENTORY_ADJUSTED = "InventoryAdjusted";
    public static final String INVENTORY_TRANSFERRED = "InventoryTransferred";
    public static final String PURCHASE_RECEIVED = "PurchaseReceived";

    private final ReportingReadModelRepository repository;

    public InventoryValuationProjector(ReportingReadModelRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean supports(String eventType) {
        return INVENTORY_ADJUSTED.equals(eventType)
                || INVENTORY_TRANSFERRED.equals(eventType)
                || PURCHASE_RECEIVED.equals(eventType);
    }

    @Override
    public void apply(ReportingEventEnvelope envelope) {
        InventoryMovementReadModel movement = envelope.payloadAs(InventoryMovementReadModel.class);
        if (movement == null || movement.businessDate() == null || movement.productId() == null) {
            // Inert on this base: no inventory-movement payload is produced until EPIC-D events are emitted.
            return;
        }
        repository.accumulateInventoryValuation(
                envelope.organizationId(),
                movement.storeId(),
                movement.businessDate(),
                movement.productId(),
                ReadModelUpsertSupport.quantity(movement.quantityDelta()),
                ReadModelUpsertSupport.money(movement.valuationDelta())
        );
    }

    @Override
    public String projectionName() {
        return PROJECTION_NAME;
    }

    @Override
    public void clear(Long organizationId) {
        repository.clearInventoryValuation(organizationId);
    }
}
