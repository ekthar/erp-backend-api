package com.none.erp.location.domain.repository;

import com.none.erp.location.domain.model.WarehouseLocation;

import java.util.List;
import java.util.Optional;

public interface WarehouseLocationRepository {

    Optional<WarehouseLocation> findById(Long id, Long organizationId);

    List<WarehouseLocation> findAll(
            Long warehouseId,
            Long parentId,
            Long organizationId,
            int limit,
            int offset
    );

    long count(Long warehouseId, Long parentId, Long organizationId);

    boolean warehouseExists(Long warehouseId, Long organizationId);

    boolean parentExistsInWarehouse(Long parentId, Long warehouseId, Long organizationId);


    boolean existsByCodeAndWarehouseId(String code, Long warehouseId);

    /**
     * Takes a transaction-scoped organization-wide advisory lock
     * ({@code pg_advisory_xact_lock}) so cycle-sensitive re-parenting updates
     * serialize: the check-then-act parent walk cannot interleave with a
     * concurrent update in the same organization.
     */
    void lockOrganizationForReparenting(Long organizationId);

    WarehouseLocation create(WarehouseLocation location);

    Optional<WarehouseLocation> update(
            WarehouseLocation location,
            Long organizationId,
            Long expectedVersion
    );
}
