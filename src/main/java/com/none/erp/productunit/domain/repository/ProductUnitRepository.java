package com.none.erp.productunit.domain.repository;

import com.none.erp.productunit.domain.model.ProductUnit;

import java.util.List;
import java.util.Optional;

public interface ProductUnitRepository {

    Optional<ProductUnit> findByIdRaw(Long id);

    List<ProductUnit> findByProductId(Long productId, int limit, int offset);

    long countByProductId(Long productId);

    boolean existsByProductAndUnit(Long productId, Long unitId);

    Optional<ProductUnit> findBaseByProductId(Long productId);

    ProductUnit create(ProductUnit productUnit);

    Optional<ProductUnit> update(ProductUnit productUnit, Long expectedVersion);
}
