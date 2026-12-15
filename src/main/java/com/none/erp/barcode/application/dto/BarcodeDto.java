package com.none.erp.barcode.application.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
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

    public enum LabelSize {
        SMALL,
        MEDIUM,
        LARGE
    }

    public record LabelPrintRequest(
            @NotEmpty(message = "At least one label item is required") List<LabelItem> items,
            @Pattern(regexp = "^(SMALL|MEDIUM|LARGE)$",
                    message = "Label size must be SMALL, MEDIUM, or LARGE") String labelSize
    ) {
        public LabelPrintRequest(List<LabelItem> items) {
            this(items, null);
        }
    }

    public record LabelConfigRequest(
            @NotBlank @Pattern(regexp = "^(SMALL|MEDIUM|LARGE)$",
                    message = "Label size must be SMALL, MEDIUM, or LARGE") String labelSize,
            Boolean showOrganizationName,
            Boolean showMrp,
            Boolean showPrice
    ) {
    }

    public record LabelConfigResponse(
            Long organizationId,
            String labelSize,
            boolean showOrganizationName,
            boolean showMrp,
            boolean showPrice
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
            boolean primary,
            ProductPayload product
    ) {
    }

    public record ProductPayload(
            Long id,
            String sku,
            String name
    ) {
    }
}
