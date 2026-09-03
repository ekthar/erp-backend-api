package com.none.erp.product.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class ProductDto {

    private ProductDto() {
    }

    public record CreateProductRequest(
            @NotBlank @Size(max = 50) String sku,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 5000) String description,
            @NotBlank @Size(max = 30) String productType,
            Boolean trackBatch,
            Boolean trackSerial,
            Boolean trackExpiry,
            @Size(max = 100) String manualBarcode,
            Long categoryId,
            Long brandId,
            Boolean weighInProduct,
            @Exists(table = "products") Long weighInProductId,
            @Exists(table = "tax_categories") Long taxCategoryId
    ) {

        public CreateProductRequest(
                String sku,
                String name,
                String description,
                String productType,
                Boolean trackBatch,
                Boolean trackSerial,
                Boolean trackExpiry
        ) {
            this(sku, name, description, productType, trackBatch, trackSerial, trackExpiry,
                    null, null, null, null, null, null);
        }

        public CreateProductRequest(
                String sku,
                String name,
                String description,
                String productType,
                Boolean trackBatch,
                Boolean trackSerial,
                Boolean trackExpiry,
                String manualBarcode
        ) {
            this(sku, name, description, productType, trackBatch, trackSerial, trackExpiry,
                    manualBarcode, null, null, null, null, null);
        }

        public CreateProductRequest(
                String sku,
                String name,
                String description,
                String productType,
                Boolean trackBatch,
                Boolean trackSerial,
                Boolean trackExpiry,
                String manualBarcode,
                Long categoryId,
                Long brandId
        ) {
            this(sku, name, description, productType, trackBatch, trackSerial, trackExpiry,
                    manualBarcode, categoryId, brandId, null, null, null);
        }
    }

    public record UpdateProductRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 5000) String description,
            @NotBlank @Size(max = 30) String productType,
            Boolean trackBatch,
            Boolean trackSerial,
            Boolean trackExpiry,
            Boolean isActive,
            @NotNull @PositiveOrZero Long expectedVersion,
            Long categoryId,
            Long brandId,
            Boolean weighInProduct,
            @Exists(table = "products") Long weighInProductId,
            @Exists(table = "tax_categories") Long taxCategoryId
    ) {
        public UpdateProductRequest(
                String name,
                String description,
                String productType,
                Boolean trackBatch,
                Boolean trackSerial,
                Boolean trackExpiry,
                Boolean isActive,
                Long expectedVersion
        ) {
            this(name, description, productType, trackBatch, trackSerial, trackExpiry, isActive,
                    expectedVersion, null, null, null, null, null);
        }
    }

    public record ChangeProductStatusRequest(
            @NotNull @PositiveOrZero Long expectedVersion
    ) {
    }

    public record ProductResponse(
            Long id,
            Long organizationId,
            String sku,
            String name,
            String description,
            Long categoryId,
            Long brandId,
            String productType,
            Boolean trackBatch,
            Boolean trackSerial,
            Boolean trackExpiry,
            Boolean isActive,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            Boolean weighInProduct,
            Long weighInProductId,
            Long taxCategoryId
    ) {
    }
}
