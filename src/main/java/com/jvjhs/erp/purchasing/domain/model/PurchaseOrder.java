package com.jvjhs.erp.purchasing.domain.model;

import java.time.LocalDate;
import java.util.List;

public record PurchaseOrder(
        Long id,
        Long organizationId,
        Long storeId,
        Long supplierId,
        Long warehouseId,
        String orderNo,
        String status,
        Long version,
        LocalDate orderDate,
        LocalDate expectedDate,
        List<PurchaseOrderLine> lines
) {
}
