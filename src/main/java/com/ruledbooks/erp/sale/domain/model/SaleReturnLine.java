package com.ruledbooks.erp.sale.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record SaleReturnLine(
        Long id,
        Long saleReturnId,
        Long originalSaleLineId,
        Long productId,
        Long productBatchId,
        Long productUnitId,
        BigDecimal quantity,
        BigDecimal refundAmount,
        OffsetDateTime createdAt
) {}
