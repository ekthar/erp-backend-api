package com.none.erp.productunit.domain.repository;

import com.none.erp.productunit.domain.model.ProductUnit;

import java.util.List;
import java.util.Optional;

public interface ProductUnitRepository {
    Optional<ProductUnit> findByIdRaw(Long id, Long organizationId);
    List<ProductUnit> findByProductId(Long productId, Long organizationId, int limit, int offset);
    long countByProductId(Long productId, Long organizationId);
    boolean existsByProductAndUnit(Long productId, Long unitId, Long organizationId);
    Optional<ProductUnit> findBaseByProductId(Long productId, Long organizationId);
    ProductUnit create(ProductUnit productUnit);
    Optional<ProductUnit> update(ProductUnit productUnit, Long organizationId, Long expectedVersion);
}
