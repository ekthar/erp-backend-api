package com.ruledbooks.erp.image.application.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.OffsetDateTime;

public final class ProductImageDto {

    private ProductImageDto() {
    }

    public record ProductImageResponse(
            Long id,
            Long productId,
            String uri,
            String objectKey,
            String contentType,
            Long fileSizeBytes,
            int displayOrder,
            boolean primary,
            Long version,
            OffsetDateTime createdAt
    ) {
    }

    public record UpdateImageRequest(
            @NotNull @PositiveOrZero Integer displayOrder,
            @NotNull Boolean primary,
            @NotNull @PositiveOrZero Long expectedVersion
    ) {
    }
}
