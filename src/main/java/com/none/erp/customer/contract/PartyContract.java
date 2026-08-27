package com.none.erp.customer.contract;

public interface PartyContract {
    boolean isSupplierInOrganization(Long organizationId, Long supplierId);
}
