package com.none.erp.variant.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.Map;

public final class VariantDto {
    private VariantDto() { }
    public record CreateVariantRequest(
            @NotNull @PositiveOrZero @Exists(table = "products") Long productId,
            @NotBlank @Size(max = 50) String variantCode,
            @NotBlank @Size(max = 150) String name,
            Map<String, Object> attributes
    ) { }
    public record UpdateVariantRequest(
            @NotBlank @Size(max = 150) String name,
            Map<String, Object> attributes,
            @NotNull Boolean isActive,
            @NotNull @PositiveOrZero Long expectedVersion
    ) { }
    public record VariantResponse(
            Long id,
            Long organizationId,
            Long productId,
            String variantCode,
            String name,
            Map<String, Object> attributes,
            boolean active,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) { }
}
