package com.ruledbooks.erp.category.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class CategoryDto {
    private CategoryDto() {}

    public record CreateCategoryRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 120) String name,
            @PositiveOrZero Long parentId) {}

    public record UpdateCategoryRequest(
            @NotBlank @Size(max = 120) String name,
            @PositiveOrZero Long parentId,
            @NotNull Boolean isActive,
            @NotNull @PositiveOrZero Long expectedVersion) {}

    public record CategoryResponse(
            Long id, Long organizationId, Long parentId, String code, String name,
            boolean active, Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt) {}
}
