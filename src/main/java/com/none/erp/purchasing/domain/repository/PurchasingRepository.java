package com.none.erp.purchasing.domain.repository;

import com.none.erp.purchasing.domain.model.PurchaseOrder;

import java.util.Optional;

public interface PurchasingRepository {
    String nextOrderNumber(Long organizationId, Long storeId, String financialYear);

    PurchaseOrder create(PurchaseOrder order);

    Optional<PurchaseOrder> find(Long organizationId, Long id);

    boolean approve(Long organizationId, Long orderId);
}
