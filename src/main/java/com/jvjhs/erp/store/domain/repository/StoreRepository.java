package com.jvjhs.erp.store.domain.repository;

import com.jvjhs.erp.shared.application.dto.ResponseDto;
import com.jvjhs.erp.store.domain.model.Store;

import java.util.List;
import java.util.Optional;

public interface StoreRepository {
    Optional<Store> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Store> findByCodeAndOrganizationId(String code, Long organizationId);
    ResponseDto.PageResult<Store> findAllByOrganizationId(Long organizationId, String search, int limit, int offset);
    long countByOrganizationId(Long organizationId);
    Store save(Store store);
    boolean existsByCodeAndOrganizationId(String code, Long organizationId);
    Integer removebyId(Long id);
}