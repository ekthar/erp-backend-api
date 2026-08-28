package com.none.erp.reporting.application.projection;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Reporting-LOCAL, minimal projection of an EPIC-D inventory movement event payload
 * ({@code InventoryAdjusted}/{@code InventoryTransferred}/{@code PurchaseReceived}).
 *
 * <p>Defined now so the {@code InventoryValuationProjector} skeleton compiles, but it stays
 * inert on this base because the mapper does not yet parse an inventory payload (those events
 * are not emitted until EPIC-D merges). It is reporting-owned and minimal, so it will not
 * collide with EPIC-D's own event classes.</p>
 */
public record InventoryMovementReadModel(
        Long productId,
        Long storeId,
        LocalDate businessDate,
        BigDecimal quantityDelta,
        BigDecimal valuationDelta
) {
}
