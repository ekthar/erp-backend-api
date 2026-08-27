package com.none.erp.pricing.contract;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Cross-module port to the centralized pricing engine (plan F-08.4). Other
 * modules (sale, purchasing, POS adapters) resolve prices through this
 * contract instead of importing pricing internals, mirroring the
 * ProductContract / UnitContract boundary pattern.
 */
public interface PricingContract {

    /**
     * Resolves the effective unit price for one product/variant/unit line:
     * store-scoped price list lookup with customer-group price list and
     * customer-group discount applied. Promotions and coupons are NOT applied
     * here — they are cart/checkout-time concerns handled by PricingService
     * {@code calculate}.
     */
    ResolvedPrice resolveUnitPrice(ResolvePriceRequest request);

    record ResolvePriceRequest(
            Long organizationId,
            Long storeId,
            Long productId,
            Long productVariantId,
            Long productUnitId,
            BigDecimal quantity,
            Long customerGroupId,
            OffsetDateTime at
    ) {
    }

    record ResolvedPrice(
            Long priceListId,
            Long productId,
            Long productVariantId,
            Long productUnitId,
            BigDecimal unitPrice,
            BigDecimal groupDiscountPercent,
            BigDecimal effectiveUnitPrice,
            OffsetDateTime resolvedAt
    ) {
    }
}
