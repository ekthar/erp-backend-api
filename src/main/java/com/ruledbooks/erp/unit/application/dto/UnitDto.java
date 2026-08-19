package com.ruledbooks.erp.unit.application.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class UnitDto {

    private UnitDto() {
    }

    public record CreateUnitRequest(
            @NotBlank @Size(max = 20) String code,
            @NotBlank @Size(max = 50) String name,
            @NotNull @Min(0) @Max(32767) Integer decimalScale
    ) {
    }

    public record UpdateUnitRequest(
            @NotBlank @Size(max = 50) String name,
            @NotNull @Min(0) @Max(32767) Integer decimalScale,
            @NotNull @PositiveOrZero Long expectedVersion
    ) {
    }

    public record UnitResponse(
            Long id,
            Long organizationId,
            String code,
            String name,
            Integer decimalScale,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
    }
}
