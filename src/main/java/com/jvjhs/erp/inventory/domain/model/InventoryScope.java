package com.jvjhs.erp.inventory.domain.model;

public record InventoryScope(
        Long organizationId,
        Long storeId,
        Long warehouseId,
        Long productId,
        Long productBatchId,
        Long productUnitId,
        boolean allowNegativeStock
) {
}
