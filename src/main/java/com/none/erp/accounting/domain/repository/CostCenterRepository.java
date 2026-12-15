package com.none.erp.accounting.domain.repository;

import com.none.erp.accounting.domain.model.CostCenter;
import com.none.erp.accounting.domain.model.CostCenterReportRow;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for cost-center masters. Reads and writes ONLY accounting-owned
 * tables (cost_centers, journal_entry_lines, journal_entries, accounts).
 */
public interface CostCenterRepository {

    boolean existsCostCenterCode(String code, Long organizationId);

    boolean existsCostCenterId(Long id, Long organizationId);

    Optional<CostCenter> findCostCenter(Long id, Long organizationId);

    List<CostCenter> listCostCenters(Long organizationId, int limit, int offset);

    long countCostCenters(Long organizationId);

    CostCenter createCostCenter(CostCenter costCenter);

    Optional<CostCenter> updateCostCenter(CostCenter costCenter, Long expectedVersion);

    boolean deleteCostCenter(Long id, Long organizationId);

    boolean hasJournalLines(Long costCenterId, Long organizationId);

    List<CostCenterReportRow> costCenterReport(Long organizationId, Long costCenterId,
                                               LocalDate from, LocalDate to);
}
