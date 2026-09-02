package com.none.erp.organization.domain.repository;

import com.none.erp.organization.domain.model.Organization;
import com.none.erp.shared.application.dto.ResponseDto;

import java.util.Optional;

public interface OrganizationRepository {
    Optional<Organization> findById(Long id);
    Optional<Organization> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Organization> findByCode(String code);
    ResponseDto.PageResult<Organization> findAll(Long organizationId, String search, int limit, int offset);
    long count();
    Organization save(Organization organization);
    boolean existsByCode(String code);
}