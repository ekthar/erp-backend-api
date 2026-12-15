package com.none.erp.accounting.period;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** DTOs for the accounting-period workflow and its year-end carry-forward result. */
public final class PeriodDto {
    private PeriodDto() { }

    public record CreatePeriodRequest(
            @NotBlank @Size(max = 30) String periodName,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate
    ) { }

    /** Retained earnings must be an account of the caller's organization (@Exists org-scoped). */
    public record CloseYearRequest(
            @NotNull @Exists(table = "accounts", organizationScoped = true) Long retainedEarningsAccountId
    ) { }

    public record PeriodResponse(
            Long id, Long organizationId, String periodName, LocalDate startDate, LocalDate endDate,
            String status, Long closedBy, OffsetDateTime closedAt, Long version,
            OffsetDateTime createdAt, OffsetDateTime updatedAt
    ) { }

    public record CloseYearResponse(
            Long periodId, String periodName, String newStatus,
            Long journalEntryId, BigDecimal netProfit, boolean journalPosted
    ) { }
}
