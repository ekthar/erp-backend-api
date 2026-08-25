package com.none.erp.category.domain.repository;

import com.none.erp.category.domain.model.Category;
import java.util.List;
import java.util.Optional;

public interface CategoryRepository {
    Optional<Category> findByIdAndOrganizationId(Long id, Long organizationId);
    List<Category> findAllByOrganizationId(Long organizationId, int limit, int offset, String search);
    long countByOrganizationId(Long organizationId, String search);
    Optional<Category> findByCodeAndOrganizationId(String code, Long organizationId);
    List<Category> findByNameAndOrganizationId(String name, Long organizationId);
    List<Category> findAllForLookup(Long organizationId);
    boolean existsByCodeAndOrganizationId(String code, Long organizationId);
    boolean existsByIdAndOrganizationId(Long id, Long organizationId);
    Category create(Category category);
    Optional<Category> update(Category category, Long expectedVersion);
}
