package com.ruledbooks.erp.inventory.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public class InventoryMovement {

    private final Long id;
    private final Long organizationId;
    private final Long storeId;
    private final Long warehouseId;
    private final Long productId;
    private final Long productBatchId;
    private final Long productUnitId;
    private final String movementType;
    private final BigDecimal quantity;
    private final BigDecimal unitCost;
    private final String referenceType;
    private final Long referenceId;
    private final Long reversalOfMovementId;
    private final OffsetDateTime occurredAt;
    private final String idempotencyKey;
    private final OffsetDateTime createdAt;

    public InventoryMovement(
            Long id,
            Long organizationId,
            Long storeId,
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            String movementType,
            BigDecimal quantity,
            BigDecimal unitCost,
            String referenceType,
            Long referenceId,
            Long reversalOfMovementId,
            OffsetDateTime occurredAt,
            String idempotencyKey,
            OffsetDateTime createdAt
    ) {
        this.id = id;
        this.organizationId = organizationId;
        this.storeId = storeId;
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.productBatchId = productBatchId;
        this.productUnitId = productUnitId;
        this.movementType = movementType;
        this.quantity = quantity;
        this.unitCost = unitCost;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.reversalOfMovementId = reversalOfMovementId;
        this.occurredAt = occurredAt;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getStoreId() {
        return storeId;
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

    public String getMovementType() {
        return movementType;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public String getReferenceType() {
        return referenceType;
    }

    public Long getReferenceId() {
        return referenceId;
    }

    public Long getReversalOfMovementId() {
        return reversalOfMovementId;
    }

    public OffsetDateTime getOccurredAt() {
        return occurredAt;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
