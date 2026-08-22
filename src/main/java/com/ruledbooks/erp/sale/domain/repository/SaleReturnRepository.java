package com.ruledbooks.erp.sale.domain.repository;

import com.ruledbooks.erp.sale.domain.model.SaleReturn;

import java.math.BigDecimal;
import java.util.Optional;

public interface SaleReturnRepository {
    Optional<SaleReturn> findByIdempotencyKey(String key, Long organizationId);
    void lockIdempotencyKey(Long organizationId, String idempotencyKey);
    BigDecimal returnedQuantity(Long originalSaleLineId, Long organizationId);
    BigDecimal returnedRefundAmount(Long originalSaleLineId, Long organizationId);
    SaleReturn create(SaleReturn saleReturn);
}
