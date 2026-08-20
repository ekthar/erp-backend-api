package com.ruledbooks.erp.inventory.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class InventoryDto {

    private InventoryDto() {
    }

    public record BalanceResponse(
            Long id,
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            BigDecimal quantity,
            BigDecimal reservedQuantity,
            Long version,
            OffsetDateTime updatedAt
    ) {
    }

    public record CreateMovementRequest(
            @NotNull Long warehouseId,
            @NotNull Long productId,
            Long productBatchId,
            @NotNull Long productUnitId,
            @NotBlank @Size(max = 30)
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Movement type must be uppercase alphanumeric")
            String movementType,
            @NotNull @Digits(integer = 12, fraction = 6) BigDecimal quantity,
            @NotNull
            @DecimalMin(value = "0.0", inclusive = true)
            @Digits(integer = 12, fraction = 6)
            BigDecimal unitCost,
            @NotBlank @Size(max = 40)
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Reference type must be uppercase alphanumeric")
            String referenceType,
            @NotNull Long referenceId,
            OffsetDateTime occurredAt,
            @NotBlank @Size(max = 100) String idempotencyKey
    ) {
    }

    public record ReversalRequest(
            @NotBlank @Size(max = 100) String idempotencyKey,
            OffsetDateTime occurredAt
    ) {
    }

    public record MovementResponse(
            Long id,
            Long organizationId,
            Long storeId,
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            String movementType,
            BigDecimal quantity,
            BigDecimal unitCost,
            String referenceType,
            Long referenceId,
            Long reversalOfMovementId,
            OffsetDateTime occurredAt,
            String idempotencyKey,
            OffsetDateTime createdAt
    ) {
    }

    public record PostMovementResponse(
            MovementResponse movement,
            BalanceResponse balance
    ) {
    }
}
