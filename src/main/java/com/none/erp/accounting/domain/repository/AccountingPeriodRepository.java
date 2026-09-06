package com.none.erp.accounting.domain.repository;

import com.none.erp.accounting.domain.model.AccountingPeriod;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for accounting periods. Read by the {@code JournalPostingEngine}
 * posting guard (resolve the period covering an entry date) and by the period
 * lifecycle workflow (create / close / reopen / lock / close-year).
 */
public interface AccountingPeriodRepository {

    Optional<AccountingPeriod> findPeriod(Long id, Long organizationId);

    /** The single period whose [start_date, end_date] contains the given date, if any. */
    Optional<AccountingPeriod> findPeriodCovering(Long organizationId, LocalDate date);

    /** True when an existing period of the org intersects [start, end]; optionally excluding one id (update path). */
    boolean overlapsPeriod(Long organizationId, LocalDate start, LocalDate end, Long excludeId);

    List<AccountingPeriod> listPeriods(Long organizationId, int limit, int offset);

    long countPeriods(Long organizationId);

    AccountingPeriod createPeriod(AccountingPeriod period);

    /**
     * Optimistically transitions the period status (version check as the backstop) and,
     * for close/lock transitions, stamps closed_by/closed_at. Empty when the version
     * conflicted or the row disappeared.
     */
    Optional<AccountingPeriod> updatePeriodStatus(Long id, Long organizationId, String newStatus,
                                                  Long expectedVersion, Long closedBy, OffsetDateTime closedAt);

    /** True when a LOCKED period starts strictly after the given date (blocks reopen). */
    boolean existsLockedPeriodStartingAfter(Long organizationId, LocalDate startDate);

    /** True when a CLOSED or LOCKED period ends strictly after the given date (blocks close-year). */
    boolean existsClosedOrLockedPeriodEndingAfter(Long organizationId, LocalDate endDate);
}
