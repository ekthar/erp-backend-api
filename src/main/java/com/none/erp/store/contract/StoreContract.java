package com.none.erp.store.contract;

public interface StoreContract {
    boolean existsByIdAndOrganizationId(Long storeId, Long organizationId);
}
