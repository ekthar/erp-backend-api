package com.jvjhs.erp.payment.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

public class PaymentTransactionDto {

    public record CreatePaymentTransactionRequest(
            @NotBlank @Size(max = 50) String provider,
            @Size(max = 150) String providerTransactionId,
            @Size(max = 100) String requestId,
            @Size(max = 50) String responseCode,
            @Size(max = 500) String responseMessage,
            @NotBlank @Size(max = 20) String status,
            @NotNull OffsetDateTime processedAt
    ) {}

    public record PaymentTransactionResponse(
            Long id,
            Long paymentId,
            String provider,
            String providerTransactionId,
            String requestId,
            String responseCode,
            String responseMessage,
            String status,
            OffsetDateTime processedAt,
            OffsetDateTime createdAt
    ) {}
}