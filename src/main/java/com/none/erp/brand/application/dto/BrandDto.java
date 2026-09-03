package com.none.erp.brand.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class BrandDto {

    private BrandDto() {
    }

    public record CreateBrandRequest(
            @NotBlank @Size(max = 120) String name) {
    }

    public record UpdateBrandRequest(
            @NotBlank @Size(max = 120) String name,
            @NotNull Boolean isActive,
            @NotNull @PositiveOrZero Long expectedVersion) {
    }

    public record BrandResponse(
            Long id,
            Long organizationId,
            String name,
            boolean active,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
    }
}
