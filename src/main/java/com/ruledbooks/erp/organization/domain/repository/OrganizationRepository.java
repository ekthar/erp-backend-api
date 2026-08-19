package com.ruledbooks.erp.organization.domain.repository;

import com.ruledbooks.erp.organization.domain.model.Organization;

import java.util.List;
import java.util.Optional;

public interface OrganizationRepository {
    Optional<Organization> findById(Long id);
    Optional<Organization> findByCode(String code);
    List<Organization> findAll(int limit, int offset);
    long count();
    Organization save(Organization organization);
    boolean existsByCode(String code);
}