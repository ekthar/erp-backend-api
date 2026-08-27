package com.none.erp.payment.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class RazorpayPaymentDto {
    private RazorpayPaymentDto() {}

    public record CreateOrderRequest(
            @NotNull Long saleId,
            @NotBlank @Size(max = 100) String idempotencyKey) {}

    public record VerifyPaymentRequest(
            @NotBlank @Size(max = 100) String providerOrderId,
            @NotBlank @Size(max = 100) String providerPaymentId,
            @NotBlank @Size(max = 256) String signature) {}

    public record OrderResponse(
            Long id,
            Long saleId,
            String provider,
            String providerOrderId,
            String idempotencyKey,
            BigDecimal amount,
            String currency,
            String status,
            String providerPaymentId,
            OffsetDateTime createdAt,
            OffsetDateTime verifiedAt) {}

    public record WebhookResponse(String eventId, String eventType, String status) {}
}
