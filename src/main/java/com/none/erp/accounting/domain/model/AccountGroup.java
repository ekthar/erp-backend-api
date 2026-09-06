package com.none.erp.accounting.domain.model;

import java.time.OffsetDateTime;

/** Mutable chart-of-accounts group aggregate. */
public final class AccountGroup {
    private Long id;
    private Long organizationId;
    private Long parentId;
    private String code;
    private String name;
    private String shortName;
    private String groupType;
    private boolean system;
    private boolean active;
    private Long version;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Long createdBy;
    private Long updatedBy;

    public AccountGroup(Long id, Long organizationId, Long parentId, String code, String name,
                        String shortName, String groupType, boolean system, boolean active, Long version,
                        OffsetDateTime createdAt, OffsetDateTime updatedAt, Long createdBy, Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.parentId = parentId;
        this.code = code;
        this.name = name;
        this.shortName = shortName;
        this.groupType = groupType;
        this.system = system;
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
    public String getShortName() { return shortName; }
    public String getGroupType() { return groupType; }
    public boolean isSystem() { return system; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }

    public void setParentId(Long parentId) { this.parentId = parentId; }
    public void setName(String name) { this.name = name; }
    public void setShortName(String shortName) { this.shortName = shortName; }
    public void setGroupType(String groupType) { this.groupType = groupType; }
    public void setActive(boolean active) { this.active = active; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
    public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }
}
