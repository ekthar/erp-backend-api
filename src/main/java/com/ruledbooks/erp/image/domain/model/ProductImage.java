package com.ruledbooks.erp.image.domain.model;

import java.time.OffsetDateTime;

public final class ProductImage {

    private final Long id;
    private final Long productId;
    private final String uri;
    private final String objectKey;
    private final String contentType;
    private final Long fileSizeBytes;
    private final int displayOrder;
    private final boolean primary;
    private final Long version;
    private final OffsetDateTime createdAt;

    public ProductImage(
            Long id,
            Long productId,
            String uri,
            String objectKey,
            String contentType,
            Long fileSizeBytes,
            int displayOrder,
            boolean primary,
            Long version,
            OffsetDateTime createdAt
    ) {
        this.id = id;
        this.productId = productId;
        this.uri = uri;
        this.objectKey = objectKey;
        this.contentType = contentType;
        this.fileSizeBytes = fileSizeBytes;
        this.displayOrder = displayOrder;
        this.primary = primary;
        this.version = version;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getProductId() {
        return productId;
    }

    public String getUri() {
        return uri;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public String getContentType() {
        return contentType;
    }

    public Long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public boolean isPrimary() {
        return primary;
    }

    public Long getVersion() {
        return version;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
