package com.ruledbooks.erp.unit.domain.repository;

import com.ruledbooks.erp.unit.domain.model.Unit;

import java.util.List;
import java.util.Optional;

public interface UnitRepository {

    Optional<Unit> findByIdAndOrganizationId(Long id, Long organizationId);

    List<Unit> findAllByOrganizationId(Long organizationId, int limit, int offset, String search);

    long countByOrganizationId(Long organizationId, String search);

    boolean existsByCodeAndOrganizationId(String code, Long organizationId);

    Unit create(Unit unit);

    Optional<Unit> update(Unit unit, Long expectedVersion);
}
