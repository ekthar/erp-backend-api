package com.none.erp.product.contract;

public interface ProductContract {
    boolean existsInOrganization(Long organizationId, Long productId);

    boolean productUnitBelongsToProduct(Long organizationId, Long productId, Long productUnitId);
}
