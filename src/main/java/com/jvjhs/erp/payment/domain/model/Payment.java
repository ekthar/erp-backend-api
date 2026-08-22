package com.jvjhs.erp.payment.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public class Payment {

    private final Long id;
    private final Long organizationId;
    private final Long saleId;
    private final Long paymentMethodId;
    private final BigDecimal amount;
    private final String currency;
    private final String referenceNo;
    private final String authorizationCode;
    private final String status;
    private final OffsetDateTime paidAt;
    private final Long receivedBy;
    private final OffsetDateTime createdAt;

    public Payment(
            Long id,
            Long organizationId,
            Long saleId,
            Long paymentMethodId,
            BigDecimal amount,
            String currency,
            String referenceNo,
            String authorizationCode,
            String status,
            OffsetDateTime paidAt,
            Long receivedBy,
            OffsetDateTime createdAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.saleId = saleId;
        this.paymentMethodId = paymentMethodId;
        this.amount = amount;
        this.currency = currency;
        this.referenceNo = referenceNo;
        this.authorizationCode = authorizationCode;
        this.status = status;
        this.paidAt = paidAt;
        this.receivedBy = receivedBy;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getSaleId() { return saleId; }
    public Long getPaymentMethodId() { return paymentMethodId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getReferenceNo() { return referenceNo; }
    public String getAuthorizationCode() { return authorizationCode; }
    public String getStatus() { return status; }
    public OffsetDateTime getPaidAt() { return paidAt; }
    public Long getReceivedBy() { return receivedBy; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}