package com.ruledbooks.erp.sale.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class SaleLine {
    private final Long id;
    private final Long saleId;
    private final Integer lineNo;
    private final Long productId;
    private final Long productVariantId;
    private final Long productBatchId;
    private final Long productUnitId;
    private final String barcode;
    private final BigDecimal quantity;
    private final BigDecimal freeQuantity;
    private final BigDecimal unitPrice;
    private final BigDecimal grossAmount;
    private final BigDecimal discountAmount;
    private final BigDecimal taxableAmount;
    private final BigDecimal taxAmount;
    private final BigDecimal netAmount;
    private final BigDecimal costAmount;
    private final BigDecimal marginAmount;
    private final OffsetDateTime createdAt;

    public SaleLine(Long id, Long saleId, Integer lineNo, Long productId, Long productVariantId,
                    Long productBatchId, Long productUnitId, String barcode,
                    BigDecimal quantity, BigDecimal freeQuantity, BigDecimal unitPrice,
                    BigDecimal grossAmount, BigDecimal discountAmount, BigDecimal taxableAmount,
                    BigDecimal taxAmount, BigDecimal netAmount, BigDecimal costAmount,
                    BigDecimal marginAmount, OffsetDateTime createdAt) {
        this.id = id;
        this.saleId = saleId;
        this.lineNo = lineNo;
        this.productId = productId;
        this.productVariantId = productVariantId;
        this.productBatchId = productBatchId;
        this.productUnitId = productUnitId;
        this.barcode = barcode;
        this.quantity = quantity;
        this.freeQuantity = freeQuantity;
        this.unitPrice = unitPrice;
        this.grossAmount = grossAmount;
        this.discountAmount = discountAmount;
        this.taxableAmount = taxableAmount;
        this.taxAmount = taxAmount;
        this.netAmount = netAmount;
        this.costAmount = costAmount;
        this.marginAmount = marginAmount;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getSaleId() { return saleId; }
    public Integer getLineNo() { return lineNo; }
    public Long getProductId() { return productId; }
    public Long getProductVariantId() { return productVariantId; }
    public Long getProductBatchId() { return productBatchId; }
    public Long getProductUnitId() { return productUnitId; }
    public String getBarcode() { return barcode; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getFreeQuantity() { return freeQuantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getGrossAmount() { return grossAmount; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxableAmount() { return taxableAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getNetAmount() { return netAmount; }
    public BigDecimal getCostAmount() { return costAmount; }
    public BigDecimal getMarginAmount() { return marginAmount; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
