package com.ruledbooks.erp.product.domain.repository;

import com.ruledbooks.erp.product.domain.model.Product;

import java.util.List;
import java.util.Optional;

public interface ProductRepository {

    Optional<Product> findByIdAndOrganizationId(Long id, Long organizationId);

    List<Product> findAllByOrganizationId(Long organizationId, int limit, int offset, String search, Boolean active);

    long countByOrganizationId(Long organizationId, String search, Boolean active);

    boolean existsBySku(String sku);

    Product create(Product product);

    Optional<Product> update(Product product, Long expectedVersion);
}
