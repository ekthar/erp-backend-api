package com.none.erp.payment.application.dto;

import jakarta.validation.constraints.Size;

public class PaymentGatewayDto {

    public record CreateGatewayOrderRequest(
            @Size(max = 100) String requestId
    ) {}

    public record GatewayOrderResponse(
            String provider,
            String gatewayOrderId,
            long amountMinor,
            String currency,
            String keyId
    ) {}

    public record WebhookAcknowledgement(boolean processed, String event) {}
}