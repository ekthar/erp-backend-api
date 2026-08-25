package com.none.erp.purchasing.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface PurchasingExportRepository {
    List<PurchaseOrderExportRow> findPurchaseOrders(Long organizationId, Long storeId, Long supplierId, String status);

    record PurchaseOrderExportRow(
            Long orderId,
            Long storeId,
            Long supplierId,
            Long warehouseId,
            String orderNo,
            LocalDate orderDate,
            LocalDate expectedDate,
            String status,
            Long version,
            Long lineId,
            Long productId,
            Long productUnitId,
            BigDecimal orderedQty,
            BigDecimal receivedQty,
            BigDecimal unitCost
    ) {
    }
}
