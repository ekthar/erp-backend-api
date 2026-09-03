package com.none.erp.pricing.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class PricingModels {

    private PricingModels() {
    }

    public record PriceList(
            Long id,
            Long organizationId,
            Long storeId,
            String code,
            String name,
            String currency,
            boolean taxInclusive,
            OffsetDateTime validFrom,
            OffsetDateTime validTo,
            boolean active,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            List<PriceItem> items) {
    }

    public record PriceItem(
            Long id,
            Long priceListId,
            Long productId,
            Long productVariantId,
            Long productUnitId,
            Long productBatchId,
            BigDecimal price,
            BigDecimal minQty,
            BigDecimal maxQty,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
    }
}
