package com.none.erp.accounting.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** DTOs for the cost-center master and its ledger-wise report. */
public final class CostCenterDto {
    private CostCenterDto() { }

    public record CreateCostCenterRequest(
            Long parentId,
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 100) String name
    ) { }

    public record UpdateCostCenterRequest(
            @NotBlank @Size(max = 100) String name,
            Long parentId,
            boolean active,
            @NotNull Long expectedVersion
    ) { }

    public record CostCenterResponse(
            Long id, Long organizationId, Long parentId, String code, String name,
            boolean active, Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt
    ) { }

    public record CostCenterReportLine(
            Long accountId, String accountCode, String accountName,
            BigDecimal debit, BigDecimal credit
    ) { }

    public record CostCenterReportResponse(
            Long costCenterId, String costCenterCode, String costCenterName,
            LocalDate from, LocalDate to, List<CostCenterReportLine> lines,
            BigDecimal totalDebit, BigDecimal totalCredit
    ) { }
}
