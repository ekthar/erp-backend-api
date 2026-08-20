package com.ruledbooks.erp.location.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class WarehouseLocationDto {

    private WarehouseLocationDto() {
    }

    public record CreateLocationRequest(
            @NotNull Long warehouseId,
            @NotBlank
            @Size(max = 50)
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Code must be uppercase alphanumeric")
            String code,
            @NotBlank @Size(max = 100) String name,
            Long parentId
    ) {
    }

    public record UpdateLocationRequest(
            @NotBlank @Size(max = 100) String name,
            Long parentId,
            @NotNull Boolean active,
            @NotNull Long expectedVersion
    ) {
    }

    public record StatusChangeRequest(
            @NotNull Long expectedVersion
    ) {
    }

    public record LocationResponse(
            Long id,
            Long warehouseId,
            String code,
            String name,
            Long parentId,
            Boolean active,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
    }
}
