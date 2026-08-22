package com.ruledbooks.erp.sale.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class Sale {
    private final Long id;
    private final Long organizationId;
    private final Long storeId;
    private final Long registerId;
    private final Long registerSessionId;
    private final String saleNo;
    private final String saleType;
    private final String status;
    private final Long customerId;
    private final Long employeeId;
    private final LocalDate businessDate;
    private final OffsetDateTime soldAt;
    private final BigDecimal subtotal;
    private final BigDecimal discountAmount;
    private final BigDecimal taxAmount;
    private final BigDecimal roundingAmount;
    private final BigDecimal grandTotal;
    private final String currency;
    private final Long originalSaleId;
    private final String idempotencyKey;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final List<SaleLine> lines;

    public Sale(Long id, Long organizationId, Long storeId, Long registerId, Long registerSessionId,
                String saleNo, String saleType, String status, Long customerId, Long employeeId,
                LocalDate businessDate, OffsetDateTime soldAt, BigDecimal subtotal,
                BigDecimal discountAmount, BigDecimal taxAmount, BigDecimal roundingAmount,
                BigDecimal grandTotal, String currency, Long originalSaleId, String idempotencyKey, Long version,
                OffsetDateTime createdAt, OffsetDateTime updatedAt, List<SaleLine> lines) {
        this.id = id;
        this.organizationId = organizationId;
        this.storeId = storeId;
        this.registerId = registerId;
        this.registerSessionId = registerSessionId;
        this.saleNo = saleNo;
        this.saleType = saleType;
        this.status = status;
        this.customerId = customerId;
        this.employeeId = employeeId;
        this.businessDate = businessDate;
        this.soldAt = soldAt;
        this.subtotal = subtotal;
        this.discountAmount = discountAmount;
        this.taxAmount = taxAmount;
        this.roundingAmount = roundingAmount;
        this.grandTotal = grandTotal;
        this.currency = currency;
        this.originalSaleId = originalSaleId;
        this.idempotencyKey = idempotencyKey;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.lines = lines == null ? List.of() : List.copyOf(lines);
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getStoreId() { return storeId; }
    public Long getRegisterId() { return registerId; }
    public Long getRegisterSessionId() { return registerSessionId; }
    public String getSaleNo() { return saleNo; }
    public String getSaleType() { return saleType; }
    public String getStatus() { return status; }
    public Long getCustomerId() { return customerId; }
    public Long getEmployeeId() { return employeeId; }
    public LocalDate getBusinessDate() { return businessDate; }
    public OffsetDateTime getSoldAt() { return soldAt; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getRoundingAmount() { return roundingAmount; }
    public BigDecimal getGrandTotal() { return grandTotal; }
    public String getCurrency() { return currency; }
    public Long getOriginalSaleId() { return originalSaleId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public List<SaleLine> getLines() { return lines; }
}
