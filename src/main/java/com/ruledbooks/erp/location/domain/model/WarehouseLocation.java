package com.ruledbooks.erp.location.domain.model;

import java.time.OffsetDateTime;

public class WarehouseLocation {

    private final Long id;
    private final Long warehouseId;
    private final String code;
    private final String name;
    private final Long parentId;
    private final Boolean active;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;

    public WarehouseLocation(
            Long id,
            Long warehouseId,
            String code,
            String name,
            Long parentId,
            Boolean active,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
        this.id = id;
        this.warehouseId = warehouseId;
        this.code = code;
        this.name = name;
        this.parentId = parentId;
        this.active = active;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getWarehouseId() {
        return warehouseId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public Long getParentId() {
        return parentId;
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
}
