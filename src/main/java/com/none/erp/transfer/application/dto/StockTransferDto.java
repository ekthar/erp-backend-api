package com.none.erp.transfer.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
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
            @NotNull @Exists(table = "products") Long productId,
            @Exists(table = "product_batches", organizationScoped = false) Long productBatchId,
            @NotNull @Exists(table = "product_units", organizationScoped = false) Long productUnitId,
            @NotNull @DecimalMin(value = "0.000001") @Digits(integer = 12, fraction = 6)
            BigDecimal quantity
    ) {
    }

    public record CreateRequest(
            @NotNull @Exists(table = "warehouses", organizationScoped = false) Long fromWarehouseId,
            @NotNull @Exists(table = "warehouses", organizationScoped = false) Long toWarehouseId,
            /** Destination branch (store) for cross-branch transfers. When null, the
                legacy intra-branch behavior applies: both warehouses must belong to
                the same store. When present, toWarehouseId must belong to this store
                and it must differ from the source store. */
            @Exists(table = "stores") Long toStoreId,
            @NotBlank @Size(max = 50)
            @Pattern(regexp = "(?i)^[A-Z0-9_-]+$", message = "Transfer number must be alphanumeric")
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
            Long toStoreId,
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
