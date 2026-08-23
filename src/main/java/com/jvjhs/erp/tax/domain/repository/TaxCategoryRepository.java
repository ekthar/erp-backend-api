package com.jvjhs.erp.tax.domain.repository;

import com.jvjhs.erp.tax.domain.model.TaxCategory;

import java.util.List;
import java.util.Optional;

public interface TaxCategoryRepository {

    TaxCategory create(Long organizationId, String code, String name, String hsnSac);

    Optional<TaxCategory> findById(Long organizationId, Long id);

    List<TaxCategory> findAllByOrganizationId(Long organizationId);

    boolean deactivate(Long organizationId, Long id, Long expectedVersion);

    boolean existsByCode(Long organizationId, String code);

    boolean activeCategoryExists(Long organizationId, Long categoryId);
}
