package com.ruledbooks.erp.brand.domain.repository;

import com.ruledbooks.erp.brand.domain.model.Brand;
import java.util.List;
import java.util.Optional;

public interface BrandRepository {
    Optional<Brand> findByIdAndOrganizationId(Long id, Long organizationId);
    List<Brand> findAllByOrganizationId(Long organizationId, int limit, int offset, String search);
    long countByOrganizationId(Long organizationId, String search);
    boolean existsByNameAndOrganizationId(String name, Long organizationId);
    Brand create(Brand brand);
    Optional<Brand> update(Brand brand, Long expectedVersion);
}
