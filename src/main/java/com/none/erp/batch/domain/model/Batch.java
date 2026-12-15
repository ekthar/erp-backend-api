package com.none.erp.batch.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public final class Batch {

    private final Long id;
    private final Long productId;
    private final String batchNo;
    private final LocalDate manufactureDate;
    private final LocalDate expiryDate;
    private final BigDecimal costPrice;
    private final BigDecimal mrp;
    private final Long supplierId;
    private final Long version;
    private final OffsetDateTime createdAt;

    public Batch(
            Long id,
            Long productId,
            String batchNo,
            LocalDate manufactureDate,
            LocalDate expiryDate,
            BigDecimal costPrice,
            BigDecimal mrp,
            Long version,
            OffsetDateTime createdAt
    ) {
        this(id, productId, batchNo, manufactureDate, expiryDate, costPrice, mrp, null, version, createdAt);
    }

    public Batch(
            Long id,
            Long productId,
            String batchNo,
            LocalDate manufactureDate,
            LocalDate expiryDate,
            BigDecimal costPrice,
            BigDecimal mrp,
            Long supplierId,
            Long version,
            OffsetDateTime createdAt
    ) {
        this.id = id;
        this.productId = productId;
        this.batchNo = batchNo;
        this.manufactureDate = manufactureDate;
        this.expiryDate = expiryDate;
        this.costPrice = costPrice;
        this.mrp = mrp;
        this.supplierId = supplierId;
        this.version = version;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getProductId() {
        return productId;
    }

    public String getBatchNo() {
        return batchNo;
    }

    public LocalDate getManufactureDate() {
        return manufactureDate;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public BigDecimal getCostPrice() {
        return costPrice;
    }

    public BigDecimal getMrp() {
        return mrp;
    }

    public Long getSupplierId() {
        return supplierId;
    }

    public Long getVersion() {
        return version;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
