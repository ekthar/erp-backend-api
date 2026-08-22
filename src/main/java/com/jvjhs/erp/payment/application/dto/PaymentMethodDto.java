package com.jvjhs.erp.payment.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

public class PaymentMethodDto {

    public record CreatePaymentMethodRequest(
            @NotNull @Size(max = 30) String code,
            @NotNull @Size(max = 80) String name,
            @NotNull @Size(max = 30) String methodType,
            Long ledgerAccountId,
            @NotNull Boolean requiresReference,
            @NotNull Boolean isActive
    ) {}

    public record UpdatePaymentMethodRequest(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 80) String name,
            @NotBlank @Size(max = 30) String methodType,
            Long ledgerAccountId,
            @NotNull Boolean requiresReference,
            @NotNull Boolean isActive
    ) {}

    public record PaymentMethodResponse(
            Long id,
            Long organizationId,
            String code,
            String name,
            String methodType,
            Long ledgerAccountId,
            Boolean requiresReference,
            Boolean isActive,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {}
}