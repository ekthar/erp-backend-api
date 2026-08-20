package com.ruledbooks.erp.warehouse.domain.repository;

import com.ruledbooks.erp.warehouse.domain.model.Warehouse;

import java.util.List;
import java.util.Optional;

public interface WarehouseRepository {

    Optional<Warehouse> findById(Long id, Long organizationId);

    List<Warehouse> findAll(Long organizationId, Long storeId, int limit, int offset);

    long count(Long organizationId, Long storeId);

    boolean storeExists(Long storeId, Long organizationId);

    boolean existsByCodeAndStoreId(String code, Long storeId);

    Warehouse create(Warehouse warehouse);

    Optional<Warehouse> update(Warehouse warehouse, Long organizationId, Long expectedVersion);
}
