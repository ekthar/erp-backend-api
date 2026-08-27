package com.none.erp.product.domain.model;

import java.time.OffsetDateTime;

public final class Product {

    private final Long id;
    private final Long organizationId;
    private final String sku;
    private final String name;
    private final String description;
    private final String productType;
    private final Boolean trackBatch;
    private final Boolean trackSerial;
    private final Boolean trackExpiry;
    private final Boolean isActive;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;

    public Product(Long id,
                   Long organizationId,
                   String sku,
                   String name,
                   String description,
                   String productType,
                   Boolean trackBatch,
                   Boolean trackSerial,
                   Boolean trackExpiry,
                   Boolean isActive,
                   Long version,
                   OffsetDateTime createdAt,
                   OffsetDateTime updatedAt,
                   Long createdBy,
                   Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.sku = sku;
        this.name = name;
        this.description = description;
        this.productType = productType;
        this.trackBatch = trackBatch;
        this.trackSerial = trackSerial;
        this.trackExpiry = trackExpiry;
        this.isActive = isActive;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getProductType() { return productType; }
    public Boolean isTrackBatch() { return trackBatch; }
    public Boolean isTrackSerial() { return trackSerial; }
    public Boolean isTrackExpiry() { return trackExpiry; }
    public Boolean isActive() { return isActive; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }
}
