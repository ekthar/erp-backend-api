package com.ruledbooks.erp.inventory.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public class InventoryBalance {

    private final Long id;
    private final Long warehouseId;
    private final Long productId;
    private final Long productBatchId;
    private final Long productUnitId;
    private final BigDecimal quantity;
    private final BigDecimal reservedQuantity;
    private final Long version;
    private final OffsetDateTime updatedAt;

    public InventoryBalance(
            Long id,
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            BigDecimal quantity,
            BigDecimal reservedQuantity,
            Long version,
            OffsetDateTime updatedAt
    ) {
        this.id = id;
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.productBatchId = productBatchId;
        this.productUnitId = productUnitId;
        this.quantity = quantity;
        this.reservedQuantity = reservedQuantity;
        this.version = version;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getWarehouseId() {
        return warehouseId;
    }

    public Long getProductId() {
        return productId;
    }

    public Long getProductBatchId() {
        return productBatchId;
    }

    public Long getProductUnitId() {
        return productUnitId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getReservedQuantity() {
        return reservedQuantity;
    }

    public Long getVersion() {
        return version;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
