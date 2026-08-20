package com.ruledbooks.erp.barcode.domain.model;

import java.time.OffsetDateTime;

public final class Barcode {

    private final Long id;
    private final Long productId;
    private final Long variantId;
    private final Long productUnitId;
    private final String barcode;
    private final String kind;
    private final String barcodeType;
    private final boolean primary;
    private final Long version;
    private final OffsetDateTime createdAt;

    public Barcode(
            Long id,
            Long productId,
            Long variantId,
            Long productUnitId,
            String barcode,
            String kind,
            String barcodeType,
            boolean primary,
            Long version,
            OffsetDateTime createdAt
    ) {
        this.id = id;
        this.productId = productId;
        this.variantId = variantId;
        this.productUnitId = productUnitId;
        this.barcode = barcode;
        this.kind = kind;
        this.barcodeType = barcodeType;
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

    public Long getVariantId() {
        return variantId;
    }

    public Long getProductUnitId() {
        return productUnitId;
    }

    public String getBarcode() {
        return barcode;
    }

    public String getKind() {
        return kind;
    }

    public String getBarcodeType() {
        return barcodeType;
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
