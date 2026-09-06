package com.none.erp.pdc.domain.repository;

import com.none.erp.pdc.domain.model.PdcCheque;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface PdcChequeRepository {

    /** Inserts a new cheque row (status PENDING) and returns the persisted entity. */
    PdcCheque insert(PdcCheque cheque);

    Optional<PdcCheque> findById(Long id, Long organizationId);

    /**
     * Updates the editable detail columns of a PENDING cheque. The version column is
     * bumped in-SQL and matched against {@code expectedVersion}; an empty result means
     * a concurrent modification was detected.
     */
    Optional<PdcCheque> updateDetails(PdcCheque cheque, Long expectedVersion);

    /**
     * Applies a lifecycle status transition (CLEARED / NOT_CLEARED / BOUNCED), bumping
     * the version in-SQL against {@code expectedVersion}. {@code journalEntryId} and
     * {@code clearedAt} are only non-null for posted transitions.
     */
    Optional<PdcCheque> updateStatus(Long id, Long organizationId, String status,
                                     String clearNarration, Long journalEntryId,
                                     OffsetDateTime clearedAt, Long updatedBy, Long expectedVersion);

    /**
     * Sum of PENDING + CLEARED PAYMENT cheque amounts for a post date, optionally
     * excluding one cheque (used when editing an existing cheque). Never null.
     */
    BigDecimal sumOpenPayments(Long organizationId, LocalDate postDate, Long excludeChequeId);

    /** Enriched single row (account and party names resolved) for get-by-id and print. */
    Optional<ChequeRow> findEnrichedById(Long id, Long organizationId);

    long countByFilter(Long organizationId, String direction, Long bankAccountId,
                       String status, LocalDate fromDate, LocalDate toDate);

    /** Paged enriched rows for the PDC list/report endpoints, newest post_date first. */
    List<ChequeRow> findByFilter(Long organizationId, String direction, Long bankAccountId,
                                 String status, LocalDate fromDate, LocalDate toDate,
                                 int limit, int offset);

    /**
     * Reminder sweep: inserts a {@code pdc_reminders} marker for every PENDING cheque
     * whose post_date falls in {@code [today, until]}. The composite PK makes repeats
     * impossible; returns the number of newly created markers.
     */
    int createReminders(LocalDate today, LocalDate until);

    /** Enriched report/print row: cheque fields plus resolved account and party names. */
    record ChequeRow(
            Long id,
            Long organizationId,
            String direction,
            String chequeNo,
            Long bankAccountId,
            String bankAccountName,
            Long counterLedgerAccountId,
            String counterLedgerName,
            Long partyId,
            String partyName,
            BigDecimal amount,
            LocalDate chequeDate,
            LocalDate postDate,
            String status,
            String billNo,
            Long resubmissionOfId,
            OffsetDateTime clearedAt,
            String clearNarration,
            Long journalEntryId,
            Long version,
            Long createdBy,
            Long updatedBy,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
    }
}
