package com.ruledbooks.erp.brand.domain.model;

import java.time.OffsetDateTime;

public final class Brand {
    private final Long id, organizationId, version;
    private final String name;
    private final boolean active;
    private final OffsetDateTime createdAt, updatedAt;
    public Brand(Long id, Long organizationId, String name, boolean active, Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id=id; this.organizationId=organizationId; this.name=name; this.active=active; this.version=version; this.createdAt=createdAt; this.updatedAt=updatedAt;
    }
    public Long getId(){return id;} public Long getOrganizationId(){return organizationId;} public String getName(){return name;} public boolean isActive(){return active;} public Long getVersion(){return version;} public OffsetDateTime getCreatedAt(){return createdAt;} public OffsetDateTime getUpdatedAt(){return updatedAt;}
}
