package com.ruledbooks.erp.warehouse.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class WarehouseDto {

    private WarehouseDto() {
    }

    public record CreateWarehouseRequest(
            @NotNull Long storeId,
            @NotBlank
            @Size(max = 40)
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Code must be uppercase alphanumeric")
            String code,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 30)
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Warehouse type must be uppercase alphanumeric")
            String warehouseType,
            Boolean stockWarehouse,
            Boolean allowNegativeStock
    ) {
    }

    public record UpdateWarehouseRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 30)
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Warehouse type must be uppercase alphanumeric")
            String warehouseType,
            @NotNull Boolean stockWarehouse,
            @NotNull Boolean allowNegativeStock,
            @NotNull Boolean active,
            @NotNull Long expectedVersion
    ) {
    }

    public record StatusChangeRequest(
            @NotNull Long expectedVersion
    ) {
    }

    public record WarehouseResponse(
            Long id,
            Long storeId,
            String code,
            String name,
            String warehouseType,
            Boolean stockWarehouse,
            Boolean allowNegativeStock,
            Boolean active,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
    }
}
