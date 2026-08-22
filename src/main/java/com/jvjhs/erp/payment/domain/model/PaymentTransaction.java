package com.jvjhs.erp.payment.domain.model;

import java.time.OffsetDateTime;

public class PaymentTransaction {

    private final Long id;
    private final Long paymentId;
    private final String provider;
    private final String providerTransactionId;
    private final String requestId;
    private final String responseCode;
    private final String responseMessage;
    private final String status;
    private final OffsetDateTime processedAt;
    private final OffsetDateTime createdAt;

    public PaymentTransaction(
            Long id,
            Long paymentId,
            String provider,
            String providerTransactionId,
            String requestId,
            String responseCode,
            String responseMessage,
            String status,
            OffsetDateTime processedAt,
            OffsetDateTime createdAt) {
        this.id = id;
        this.paymentId = paymentId;
        this.provider = provider;
        this.providerTransactionId = providerTransactionId;
        this.requestId = requestId;
        this.responseCode = responseCode;
        this.responseMessage = responseMessage;
        this.status = status;
        this.processedAt = processedAt;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getPaymentId() { return paymentId; }
    public String getProvider() { return provider; }
    public String getProviderTransactionId() { return providerTransactionId; }
    public String getRequestId() { return requestId; }
    public String getResponseCode() { return responseCode; }
    public String getResponseMessage() { return responseMessage; }
    public String getStatus() { return status; }
    public OffsetDateTime getProcessedAt() { return processedAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}