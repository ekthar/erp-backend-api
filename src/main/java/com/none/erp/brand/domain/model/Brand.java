package com.none.erp.brand.domain.model;

import java.time.OffsetDateTime;

public final class Brand {

    private final Long id;
    private final Long organizationId;
    private final String name;
    private final boolean active;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;

    public Brand(Long id,
                 Long organizationId,
                 String name,
                 boolean active,
                 Long version,
                 OffsetDateTime createdAt,
                 OffsetDateTime updatedAt,
                 Long createdBy,
                 Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.name = name;
        this.active = active;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
    }

    public Long getId() { return id; }

    public Long getOrganizationId() { return organizationId; }

    public String getName() { return name; }

    public boolean isActive() { return active; }

    public Long getVersion() { return version; }

    public OffsetDateTime getCreatedAt() { return createdAt; }

    public OffsetDateTime getUpdatedAt() { return updatedAt; }

    public Long getCreatedBy() { return createdBy; }

    public Long getUpdatedBy() { return updatedBy; }
}