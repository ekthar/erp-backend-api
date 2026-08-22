package com.ruledbooks.erp.sale.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class SaleReturn {
    private final Long id;
    private final Long organizationId;
    private final Long saleId;
    private final String returnNo;
    private final String reason;
    private final String status;
    private final OffsetDateTime returnedAt;
    private final OffsetDateTime createdAt;
    private final String idempotencyKey;
    private final BigDecimal refundAmount;
    private final List<SaleReturnLine> lines;

    public SaleReturn(Long id, Long organizationId, Long saleId, String returnNo, String reason, String status,
                      OffsetDateTime returnedAt, OffsetDateTime createdAt, String idempotencyKey,
                      BigDecimal refundAmount, List<SaleReturnLine> lines) {
        this.id = id;
        this.organizationId = organizationId;
        this.saleId = saleId;
        this.returnNo = returnNo;
        this.reason = reason;
        this.status = status;
        this.returnedAt = returnedAt;
        this.createdAt = createdAt;
        this.idempotencyKey = idempotencyKey;
        this.refundAmount = refundAmount;
        this.lines = List.copyOf(lines);
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getSaleId() { return saleId; }
    public String getReturnNo() { return returnNo; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public OffsetDateTime getReturnedAt() { return returnedAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public List<SaleReturnLine> getLines() { return lines; }
}
