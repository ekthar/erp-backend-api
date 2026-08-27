package com.none.erp.warehouse.contract;

public interface WarehouseContract {
    boolean belongsToStore(Long organizationId, Long storeId, Long warehouseId);
}
