package com.none.erp.barcode.application.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

public final class BarcodeDto {

    private BarcodeDto() {
    }

    public record LabelItem(
            @NotBlank(message = "Barcode is required") String barcode,
            @Min(value = 1, message = "Copies must be at least 1")
            @Max(value = 100, message = "Copies must not exceed 100") Integer copies
    ) {
    }

    public record LabelPrintRequest(
            @NotEmpty(message = "At least one label item is required") List<LabelItem> items
    ) {
    }

    public record ManualBarcodeRequest(
            @Size(max = 100) String barcode,
            @PositiveOrZero Long expectedVersion
    ) {
    }

    public record BarcodeResponse(
            Long id,
            Long productId,
            String barcode,
            String kind,
            String barcodeType,
            boolean primary,
            Long version,
            OffsetDateTime createdAt
    ) {
    }

    public record BarcodeLookupResponse(
            Long productId,
            Long variantId,
            Long productUnitId,
            String barcode,
            String kind,
            String barcodeType,
            boolean primary
    ) {
    }
}
