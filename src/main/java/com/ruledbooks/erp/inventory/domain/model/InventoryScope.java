package com.ruledbooks.erp.inventory.domain.model;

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
