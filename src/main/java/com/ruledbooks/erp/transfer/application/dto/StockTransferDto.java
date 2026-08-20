package com.ruledbooks.erp.transfer.application.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class StockTransferDto {

    private StockTransferDto() {
    }

    public record LineRequest(
            @NotNull Long productId,
            Long productBatchId,
            @NotNull Long productUnitId,
            @NotNull @DecimalMin(value = "0.000001") @Digits(integer = 12, fraction = 6)
            BigDecimal quantity
    ) {
    }

    public record CreateRequest(
            @NotNull Long fromWarehouseId,
            @NotNull Long toWarehouseId,
            @NotBlank @Size(max = 50)
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Transfer number must be uppercase alphanumeric")
            String transferNo,
            @NotEmpty @Valid List<LineRequest> lines
    ) {
    }

    public record UpdateRequest(
            @NotEmpty @Valid List<LineRequest> lines,
            @NotNull Long expectedVersion
    ) {
    }

    public record LifecycleRequest(
            @NotNull Long expectedVersion
    ) {
    }

    public record LineResponse(
            Long id,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            BigDecimal quantity
    ) {
    }

    public record Response(
            Long id,
            Long storeId,
            Long fromWarehouseId,
            Long toWarehouseId,
            String transferNo,
            String status,
            OffsetDateTime shippedAt,
            OffsetDateTime receivedAt,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            List<LineResponse> lines
    ) {
    }
}
