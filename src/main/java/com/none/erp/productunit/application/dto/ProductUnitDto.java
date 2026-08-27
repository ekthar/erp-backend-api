package com.none.erp.productunit.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class ProductUnitDto {
    private ProductUnitDto() { }

    public record CreateProductUnitRequest(
            @NotNull @Positive @Exists(table = "products") Long productId,
            @NotNull @Positive @Exists(table = "units") Long unitId,
            @NotNull @DecimalMin("0.000001") @Digits(integer = 12, fraction = 6) BigDecimal conversionFactor,
            Boolean base,
            Boolean barcodeRequired
    ) { }

    public record UpdateProductUnitRequest(
            @NotNull @DecimalMin("0.000001") @Digits(integer = 12, fraction = 6) BigDecimal conversionFactor,
            @NotNull Boolean base,
            @NotNull Boolean barcodeRequired,
            @NotNull @PositiveOrZero Long expectedVersion
    ) { }

    public record ProductUnitResponse(
            Long id,
            Long organizationId,
            Long productId,
            Long unitId,
            BigDecimal conversionFactor,
            boolean base,
            boolean barcodeRequired,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) { }
}
