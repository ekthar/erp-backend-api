package com.none.erp.product.contract;

import java.util.List;

public interface ProductContract {
    boolean existsInOrganization(Long organizationId, Long productId);

    boolean productUnitBelongsToProduct(Long organizationId, Long productId, Long productUnitId);

    /**
     * Products flagged {@code weigh_in_product} (V539), for the weighing-scale export
     * (PR issue #66). The export column specification is pending, so this carries the
     * product identity only; extend the record when the scale vendor columns are known.
     */
    List<WeighInProduct> findWeighInProducts(Long organizationId);

    record WeighInProduct(Long productId, String sku, String name) {}
}
