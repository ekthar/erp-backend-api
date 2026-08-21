package com.jvjhs.erp.payment.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public class Refund {

    private final Long id;
    private final Long organizationId;
    private final Long saleId;
    private final Long paymentId;
    private final String refundNo;
    private final BigDecimal amount;
    private final String reason;
    private final String status;
    private final OffsetDateTime refundedAt;

    public Refund(
            Long id,
            Long organizationId,
            Long saleId,
            Long paymentId,
            String refundNo,
            BigDecimal amount,
            String reason,
            String status,
            OffsetDateTime refundedAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.saleId = saleId;
        this.paymentId = paymentId;
        this.refundNo = refundNo;
        this.amount = amount;
        this.reason = reason;
        this.status = status;
        this.refundedAt = refundedAt;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getSaleId() { return saleId; }
    public Long getPaymentId() { return paymentId; }
    public String getRefundNo() { return refundNo; }
    public BigDecimal getAmount() { return amount; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public OffsetDateTime getRefundedAt() { return refundedAt; }
}