package com.none.erp.category.domain.model;

import java.time.OffsetDateTime;

public final class Category {
    private final Long id;
    private final Long organizationId;
    private final Long parentId;
    private final String code;
    private final String name;
    private final boolean active;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;

    public Category(Long id, Long organizationId, Long parentId, String code, String name,
                    boolean active, Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                    Long createdBy, Long updatedBy) {
        this.id = id; this.organizationId = organizationId; this.parentId = parentId;
        this.code = code; this.name = name; this.active = active; this.version = version;
        this.createdAt = createdAt; this.updatedAt = updatedAt;
        this.createdBy = createdBy; this.updatedBy = updatedBy;
    }

    /** Convenience constructor without audit authors (defaults to null). */
    public Category(Long id, Long organizationId, Long parentId, String code, String name,
                    boolean active, Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this(id, organizationId, parentId, code, name, active, version, createdAt, updatedAt, null, null);
    }
    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getParentId() { return parentId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }
}
