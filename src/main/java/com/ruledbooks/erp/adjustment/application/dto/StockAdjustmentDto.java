package com.ruledbooks.erp.adjustment.application.dto;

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

public final class StockAdjustmentDto {

    private StockAdjustmentDto() {
    }

    public record LineRequest(
            @NotNull Long productId,
            Long productBatchId,
            @NotNull Long productUnitId,
            @NotNull @DecimalMin(value = "0.0") @Digits(integer = 12, fraction = 6)
            BigDecimal countedQuantity,
            @NotNull @DecimalMin(value = "0.0") @Digits(integer = 12, fraction = 6)
            BigDecimal unitCost
    ) {
    }

    public record CreateRequest(
            @NotNull Long warehouseId,
            @NotBlank @Size(max = 50)
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Adjustment number must be uppercase alphanumeric")
            String adjustmentNo,
            @NotBlank @Size(max = 200) String reason,
            @NotEmpty @Valid List<LineRequest> lines
    ) {
    }

    public record UpdateRequest(
            @NotBlank @Size(max = 200) String reason,
            @NotEmpty @Valid List<LineRequest> lines,
            @NotNull Long expectedVersion
    ) {
    }

    public record ApprovalRequest(
            @NotNull Long expectedVersion
    ) {
    }

    public record LineResponse(
            Long id,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            BigDecimal systemQuantity,
            BigDecimal countedQuantity,
            BigDecimal varianceQuantity,
            BigDecimal unitCost
    ) {
    }

    public record Response(
            Long id,
            Long storeId,
            Long warehouseId,
            String adjustmentNo,
            String reason,
            String status,
            Long createdBy,
            Long approvedBy,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            List<LineResponse> lines
    ) {
    }
}
