package com.none.erp.sale.domain.repository;

import java.math.BigDecimal;
import java.util.Optional;

public interface SalePriceRepository {
    Optional<BigDecimal> findCurrentPrice(Long organizationId, Long storeId, Long registerId,
                                           Long productId, Long productUnitId, Long productBatchId,
                                           BigDecimal quantity);

    /**
     * Whether the register's active default price list declares its unit prices as
     * GST-inclusive (tax already contained in the price, so the calculator extracts tax
     * instead of stacking it). Falls back to {@code false} when no price list applies,
     * preserving the historical tax-exclusive behavior.
     */
    boolean isTaxInclusive(Long organizationId, Long storeId, Long registerId);
}
