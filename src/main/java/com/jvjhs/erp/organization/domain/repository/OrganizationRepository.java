package com.jvjhs.erp.organization.domain.repository;

import com.jvjhs.erp.organization.domain.model.Organization;
import com.jvjhs.erp.payment.application.dto.PaymentDto;

import java.util.List;
import java.util.Optional;

public interface OrganizationRepository {
    Optional<Organization> findById(Long id);
    Optional<Organization> findByCode(String code);
    PaymentDto.PageResult<Organization> findAll(Long organizationId, String search, int limit, int offset);
    long count();
    Organization save(Organization organization);
    boolean existsByCode(String code);
}