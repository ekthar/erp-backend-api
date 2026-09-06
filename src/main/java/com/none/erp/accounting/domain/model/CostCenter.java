package com.none.erp.accounting.domain.model;

import java.time.OffsetDateTime;

/** Mutable cost-center master aggregate (accounting-owned cost_centers table). */
public final class CostCenter {
    private Long id;
    private Long organizationId;
    private Long parentId;
    private String code;
    private String name;
    private boolean active;
    private Long version;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Long createdBy;
    private Long updatedBy;

    public CostCenter(Long id, Long organizationId, Long parentId, String code, String name,
                      boolean active, Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                      Long createdBy, Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.parentId = parentId;
        this.code = code;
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
    public Long getParentId() { return parentId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }

    public void setParentId(Long parentId) { this.parentId = parentId; }
    public void setName(String name) { this.name = name; }
    public void setActive(boolean active) { this.active = active; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
    public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }
}
