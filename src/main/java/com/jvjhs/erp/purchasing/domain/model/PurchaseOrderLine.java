package com.jvjhs.erp.purchasing.domain.model;

import java.math.BigDecimal;

public record PurchaseOrderLine(
        Long id,
        Long orderId,
        Long productId,
        Long productUnitId,
        BigDecimal orderedQty,
        BigDecimal receivedQty,
        BigDecimal unitCost
) {
}
