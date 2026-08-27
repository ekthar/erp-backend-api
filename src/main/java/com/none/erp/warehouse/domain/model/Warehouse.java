package com.none.erp.warehouse.domain.model;

import java.time.OffsetDateTime;

public class Warehouse {

    private final Long id;
    private final Long storeId;
    private final String code;
    private final String name;
    private final String warehouseType;
    private final Boolean stockWarehouse;
    private final Boolean allowNegativeStock;
    private final Boolean active;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;

    public Warehouse(
            Long id,
            Long storeId,
            String code,
            String name,
            String warehouseType,
            Boolean stockWarehouse,
            Boolean allowNegativeStock,
            Boolean active,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            Long createdBy,
            Long updatedBy
    ) {
        this.id = id;
        this.storeId = storeId;
        this.code = code;
        this.name = name;
        this.warehouseType = warehouseType;
        this.stockWarehouse = stockWarehouse;
        this.allowNegativeStock = allowNegativeStock;
        this.active = active;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
    }

    public Long getId() {
        return id;
    }

    public Long getStoreId() {
        return storeId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getWarehouseType() {
        return warehouseType;
    }

    public Boolean isStockWarehouse() {
        return stockWarehouse;
    }

    public Boolean allowsNegativeStock() {
        return allowNegativeStock;
    }

    public Boolean isActive() {
        return active;
    }

    public Long getVersion() {
        return version;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }
}
