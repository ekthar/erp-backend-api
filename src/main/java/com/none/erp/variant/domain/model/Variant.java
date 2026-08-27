package com.none.erp.variant.domain.model;

import java.time.OffsetDateTime;
import java.util.Map;

public final class Variant {

    private final Long id;
    private final Long productId;
    private final String variantCode;
    private final String name;
    private final Map<String, Object> attributes;
    private final boolean active;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;

    public Variant(
            Long id,
            Long productId,
            String variantCode,
            String name,
            Map<String, Object> attributes,
            boolean active,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            Long createdBy,
            Long updatedBy
    ) {
        this.id = id;
        this.productId = productId;
        this.variantCode = variantCode;
        this.name = name;
        this.attributes = attributes;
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

    public Long getProductId() {
        return productId;
    }

    public String getVariantCode() {
        return variantCode;
    }

    public String getName() {
        return name;
    }

    public Map<String, Object> getAttributes() {
        return attributes;
    }

    public boolean isActive() {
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
