package com.none.erp.store.domain.repository;

import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.store.domain.model.Store;

import java.util.Optional;

public interface StoreRepository {
    Optional<Store> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Store> findByCodeAndOrganizationId(String code, Long organizationId);

    /** Paged list with an optional business unit filter (null = all stores). */
    ResponseDto.PageResult<Store> findAllByOrganizationId(Long organizationId, String search,
                                                          Long businessUnitId, int limit, int offset);

    /** Backward-compatible overload without the business unit filter. */
    default ResponseDto.PageResult<Store> findAllByOrganizationId(Long organizationId, String search,
                                                                  int limit, int offset) {
        return findAllByOrganizationId(organizationId, search, null, limit, offset);
    }

    long countByOrganizationId(Long organizationId);
    Store save(Store store);
    boolean existsByCodeAndOrganizationId(String code, Long organizationId);
    Integer removebyId(Long id);

    /**
     * Additive assignment update: sets ONLY business_unit_id (plus audit columns) so the
     * general save() path never wipes an existing assignment. Null businessUnitId unassigns.
     */
    boolean assignBusinessUnit(Long storeId, Long organizationId, Long businessUnitId, Long updatedBy);
}