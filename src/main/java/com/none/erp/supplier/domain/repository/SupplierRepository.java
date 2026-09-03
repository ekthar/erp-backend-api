package com.none.erp.supplier.domain.repository;

import com.none.erp.supplier.domain.model.Supplier;

import java.util.List;
import java.util.Optional;

public interface SupplierRepository {

    boolean codeExists(Long organizationId, String code, Long excludingId);

    Supplier create(Supplier supplier);

    Optional<Supplier> findById(Long organizationId, Long id);

    List<Supplier> findAll(Long organizationId, String search, Boolean active, int limit, int offset);

    long count(Long organizationId, String search, Boolean active);

    Optional<Supplier> update(Supplier supplier, Long expectedVersion);

    Optional<Supplier> updateStatus(Long organizationId, Long id, boolean active, Long expectedVersion);
}
