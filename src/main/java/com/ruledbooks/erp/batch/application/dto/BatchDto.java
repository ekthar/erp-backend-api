package com.ruledbooks.erp.batch.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public final class BatchDto {

    private BatchDto() {
    }

    public record CreateBatchRequest(
            @NotNull @PositiveOrZero Long productId,
            @NotBlank @Size(max = 80) String batchNo,
            LocalDate manufactureDate,
            LocalDate expiryDate,
            @NotNull @DecimalMin("0.000000") BigDecimal costPrice,
            @NotNull @DecimalMin("0.000000") BigDecimal mrp
    ) {
    }

    public record BatchResponse(
            Long id,
            Long productId,
            String batchNo,
            LocalDate manufactureDate,
            LocalDate expiryDate,
            BigDecimal costPrice,
            BigDecimal mrp,
            OffsetDateTime createdAt
    ) {
    }
}
