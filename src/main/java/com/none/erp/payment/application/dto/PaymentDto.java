package com.none.erp.payment.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public class PaymentDto {

    public record CreatePaymentRequest(
            @NotNull Long saleId,
            @NotNull Long paymentMethodId,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @Size(max = 100) String referenceNo,
            @Size(max = 100) String authorizationCode,
            @NotBlank @Size(max = 20) String status,
            @NotNull OffsetDateTime paidAt,
            @NotNull Long receivedBy,
            @Size(max = 100) String idempotencyKey
    ) {}

    public record UpdatePaymentRequest(
            @NotNull Long saleId,
            @NotNull Long paymentMethodId,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @Size(max = 100) String referenceNo,
            @Size(max = 100) String authorizationCode,
            @NotBlank @Size(max = 20) String status,
            @NotNull OffsetDateTime paidAt,
            @NotNull Long receivedBy,
            @NotNull Long expectedVersion
    ) {}

    public record PaymentResponse(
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
            OffsetDateTime createdAt,
            String idempotencyKey,
            Long version
    ) {}

    public record PageResult<T>(
            java.util.List<T> content,
            long totalElements
    ) {}
}