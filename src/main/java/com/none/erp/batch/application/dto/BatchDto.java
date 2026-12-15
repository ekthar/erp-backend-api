package com.none.erp.batch.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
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
            @NotNull @DecimalMin("0.000000") BigDecimal mrp,
            @Exists(table = "suppliers", column = "party_id", organizationScoped = false) Long supplierId
    ) {
        public CreateBatchRequest(
                Long productId,
                String batchNo,
                LocalDate manufactureDate,
                LocalDate expiryDate,
                BigDecimal costPrice,
                BigDecimal mrp
        ) {
            this(productId, batchNo, manufactureDate, expiryDate, costPrice, mrp, null);
        }
    }

    public record UpdateBatchRequest(
            LocalDate manufactureDate,
            LocalDate expiryDate,
            @NotNull @DecimalMin("0.000000") BigDecimal costPrice,
            @NotNull @DecimalMin("0.000000") BigDecimal mrp,
            @NotNull @PositiveOrZero Long expectedVersion,
            @Exists(table = "suppliers", column = "party_id", organizationScoped = false) Long supplierId
    ) {
        public UpdateBatchRequest(
                LocalDate manufactureDate,
                LocalDate expiryDate,
                BigDecimal costPrice,
                BigDecimal mrp,
                Long expectedVersion
        ) {
            this(manufactureDate, expiryDate, costPrice, mrp, expectedVersion, null);
        }
    }

    public record BatchResponse(
            Long id,
            Long productId,
            String batchNo,
            LocalDate manufactureDate,
            LocalDate expiryDate,
            BigDecimal costPrice,
            BigDecimal mrp,
            Long supplierId,
            Long version,
            OffsetDateTime createdAt
    ) {
    }
}
