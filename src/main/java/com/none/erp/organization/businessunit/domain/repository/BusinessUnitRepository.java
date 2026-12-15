package com.none.erp.organization.businessunit.domain.repository;

import com.none.erp.organization.businessunit.domain.model.BusinessUnit;
import com.none.erp.shared.application.dto.ResponseDto;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for business units. All reads/writes are organization-scoped
 * (a null {@code organizationId} means a super administrator operating across
 * tenants, mirroring the other repository ports).
 */
public interface BusinessUnitRepository {

    BusinessUnit insert(BusinessUnit businessUnit);

    Optional<BusinessUnit> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByCodeAndOrganizationId(String code, Long organizationId);

    ResponseDto.PageResult<BusinessUnit> findAll(Long organizationId, String search, int limit, int offset);

    /** All units for the organization (no paging) — used to build the tree. */
    List<BusinessUnit> findAllByOrganizationId(Long organizationId);

    /** Optimistic update of name/parent/active state; empty when the expected version no longer matches. */
    Optional<BusinessUnit> updateDetails(BusinessUnit businessUnit, Long expectedVersion);

    /** Optimistic activate/deactivate; empty when the expected version no longer matches. */
    Optional<BusinessUnit> updateStatus(Long id, Long organizationId, boolean active, Long updatedBy,
                                        Long expectedVersion);

    boolean deleteByIdAndOrganizationId(Long id, Long organizationId);

    /** Any store (active or not) still assigned to the unit — "ever used" delete guard. */
    long countStoresReferencing(Long businessUnitId);

    /** Active stores assigned to the unit — deactivate guard. */
    long countActiveStores(Long businessUnitId);

    /** Child units pointing at the given parent — delete guard and parent validation. */
    long countChildUnits(Long businessUnitId);
}
