package com.none.erp.organization.businessunit.domain.model;

import java.time.OffsetDateTime;

/**
 * A business unit is a franchise/multi-brand grouping of stores INSIDE one
 * organization (e.g. "Brand A", "North Franchise"). Units may nest exactly one
 * level: {@code parentId} either points at a root unit (no parent of its own) or
 * is null; deeper hierarchies and cycles are rejected by the application service.
 */
public class BusinessUnit {

    private final Long id;
    private final Long organizationId;
    private final String code;
    private final String name;
    private final Long parentId;
    private final boolean isActive;
    private final Long version;
    private final Long createdBy;
    private final Long updatedBy;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;

    public BusinessUnit(Long id, Long organizationId, String code, String name, Long parentId,
                        boolean isActive, Long version, Long createdBy, Long updatedBy,
                        OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.code = code;
        this.name = name;
        this.parentId = parentId;
        this.isActive = isActive;
        this.version = version;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public Long getParentId() { return parentId; }
    public boolean isActive() { return isActive; }
    public Long getVersion() { return version; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
