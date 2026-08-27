package com.none.erp.product.domain.repository;

import com.none.erp.product.domain.model.Product;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository {

    Optional<Product> findByIdAndOrganizationId(Long id, Long organizationId);

    List<Product> findAllByOrganizationId(Long organizationId, int limit, int offset, String search, Boolean active);

    List<Product> findAllForExport(Long organizationId, String search, Boolean active);

    long countByOrganizationId(Long organizationId, String search, Boolean active);

    boolean existsBySku(String sku);

    List<String> findExistingSkuValues(Collection<String> candidateSkus);

    List<String> findExistingNameValues(Long organizationId, Collection<String> candidateNames);

    Product create(Product product);

    Optional<Product> update(Product product, Long expectedVersion);
}
