package com.ruledbooks.erp.store.domain.repository;

import com.ruledbooks.erp.store.domain.model.Store;

import java.util.List;
import java.util.Optional;

public interface StoreRepository {
    Optional<Store> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Store> findByCodeAndOrganizationId(String code, Long organizationId);
    List<Store> findAllByOrganizationId(Long organizationId, int limit, int offset);
    long countByOrganizationId(Long organizationId);
    Store save(Store store);
    boolean existsByCodeAndOrganizationId(String code, Long organizationId);
    Integer removebyId(Long id);
}