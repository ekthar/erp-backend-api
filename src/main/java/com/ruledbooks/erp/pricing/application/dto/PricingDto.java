package com.ruledbooks.erp.pricing.application.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class PricingDto {
    private PricingDto() {}

    public record CreatePriceListRequest(@NotNull Long storeId, @NotBlank @Size(max = 40) String code,
                                         @NotBlank @Size(max = 100) String name, @NotBlank @Size(min = 3, max = 3) String currency,
                                         boolean taxInclusive, OffsetDateTime validFrom, OffsetDateTime validTo) {}
    public record UpdatePriceListRequest(@NotBlank @Size(max = 100) String name, @NotBlank @Size(min = 3, max = 3) String currency,
                                         boolean taxInclusive, OffsetDateTime validFrom, OffsetDateTime validTo,
                                         boolean active, @NotNull Long expectedVersion) {}
    public record PriceListResponse(Long id, Long organizationId, Long storeId, String code, String name, String currency,
                                    boolean taxInclusive, OffsetDateTime validFrom, OffsetDateTime validTo, boolean active,
                                    Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt, List<PriceItemResponse> items) {}
    public record AddPriceItemRequest(@NotNull Long productId, Long productVariantId, @NotNull Long productUnitId,
                                      Long productBatchId, @NotNull @DecimalMin("0.00") BigDecimal price,
                                      @NotNull @Positive BigDecimal minQty, BigDecimal maxQty) {}
    public record UpdatePriceItemRequest(@NotNull @DecimalMin("0.00") BigDecimal price, @NotNull @Positive BigDecimal minQty,
                                         BigDecimal maxQty, @NotNull Long expectedVersion) {}
    public record PriceItemResponse(Long id, Long priceListId, Long productId, Long productVariantId, Long productUnitId,
                                    Long productBatchId, BigDecimal price, BigDecimal minQty, BigDecimal maxQty, Long version,
                                    OffsetDateTime createdAt, OffsetDateTime updatedAt) {}
    public record CalculateRequest(@NotNull Long storeId, Long customerId, Long customerGroupId, @NotNull @Valid List<CalculateLine> lines,
                                   OffsetDateTime at, String couponCode) {}
    public record CalculateLine(@NotNull Long productId, Long productVariantId, @NotNull Long productUnitId,
                                @NotNull @Positive BigDecimal quantity) {}
    public record CalculateResponse(Long storeId, Long customerId, BigDecimal subtotal, BigDecimal discountAmount,
                                    BigDecimal total, List<CalculatedLine> lines, List<String> trace) {}
    public record CalculatedLine(Long productId, Long productVariantId, Long productUnitId, BigDecimal quantity,
                                 BigDecimal unitPrice, BigDecimal grossAmount, BigDecimal discountAmount,
                                 BigDecimal netAmount, Long priceListId, List<String> trace) {}
}
