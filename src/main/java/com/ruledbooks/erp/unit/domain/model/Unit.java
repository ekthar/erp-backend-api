package com.ruledbooks.erp.unit.domain.model;

import java.time.OffsetDateTime;

public final class Unit {

    private final Long id;
    private final Long organizationId;
    private final String code;
    private final String name;
    private final Integer decimalScale;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;

    public Unit(Long id,
                Long organizationId,
                String code,
                String name,
                Integer decimalScale,
                Long version,
                OffsetDateTime createdAt,
                OffsetDateTime updatedAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.code = code;
        this.name = name;
        this.decimalScale = decimalScale;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public Integer getDecimalScale() { return decimalScale; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
