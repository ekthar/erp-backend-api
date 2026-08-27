package com.none.erp.productunit.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class ProductUnit {

    private final Long id;
    private final Long productId;
    private final Long unitId;
    private final BigDecimal conversionFactor;
    private final boolean base;
    private final boolean barcodeRequired;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;

    public ProductUnit(
            Long id,
            Long productId,
            Long unitId,
            BigDecimal conversionFactor,
            boolean base,
            boolean barcodeRequired,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            Long createdBy,
            Long updatedBy
    ) {
        this.id = id;
        this.productId = productId;
        this.unitId = unitId;
        this.conversionFactor = conversionFactor;
        this.base = base;
        this.barcodeRequired = barcodeRequired;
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

    public Long getUnitId() {
        return unitId;
    }

    public BigDecimal getConversionFactor() {
        return conversionFactor;
    }

    public boolean isBase() {
        return base;
    }

    public boolean isBarcodeRequired() {
        return barcodeRequired;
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
