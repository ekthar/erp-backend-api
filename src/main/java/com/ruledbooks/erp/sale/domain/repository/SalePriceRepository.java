package com.ruledbooks.erp.sale.domain.repository;

import java.math.BigDecimal;
import java.util.Optional;

public interface SalePriceRepository {
    Optional<BigDecimal> findCurrentPrice(Long organizationId, Long storeId, Long registerId,
                                           Long productId, Long productUnitId, Long productBatchId,
                                           BigDecimal quantity);
}
