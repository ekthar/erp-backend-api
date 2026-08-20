package com.ruledbooks.erp.barcode.application.dto;

import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class BarcodeDto {

    private BarcodeDto() {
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
