package com.jvjhs.erp.purchasing.domain.repository;

import com.jvjhs.erp.purchasing.domain.model.PurchaseOrder;

import java.util.Optional;

public interface PurchasingRepository {
    boolean supplierBelongsToOrganization(Long organizationId, Long supplierId);

    boolean storeBelongsToOrganization(Long organizationId, Long storeId);

    boolean warehouseBelongsToStore(Long organizationId, Long storeId, Long warehouseId);

    boolean productBelongsToOrganization(Long organizationId, Long productId);

    boolean productUnitBelongsToProduct(Long organizationId, Long productId, Long productUnitId);

    String nextOrderNumber(Long organizationId, Long storeId, String financialYear);

    PurchaseOrder create(PurchaseOrder order);

    Optional<PurchaseOrder> find(Long organizationId, Long id);

    boolean approve(Long organizationId, Long orderId);
}
