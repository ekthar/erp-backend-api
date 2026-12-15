package com.none.erp.bankrecon.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Read-only query port over the bank_recon_bank_journal_view (journal lines
 * joined to their posting headers). This is the bankrecon module's ONLY
 * accounting-data access surface for matching; the underlying
 * journal_entries/journal_entry_lines tables are accounting-owned and are
 * never referenced from Java directly.
 */
public interface BankLedgerQueryRepository {

    /**
     * Posted journal lines on the given bank ledger account within the inclusive
     * entry-date window, in the bank's ledger sign convention:
     * signedAmount = debit - credit on the bank account line (money in = positive).
     */
    List<JournalCandidate> findPostedBankCandidates(Long organizationId, Long bankAccountId,
                                                    LocalDate fromDate, LocalDate toDate);

    /**
     * Resolves a journal entry for manual matching: its posting status and whether
     * it carries at least one line on the given bank account (with the bank-side
     * signed amount when it does). Empty when the entry does not exist in the org.
     */
    Optional<BankLedgerEntry> findBankLedgerEntry(Long organizationId, Long journalEntryId,
                                                  Long bankAccountId);

    /** One candidate journal line for matching. */
    record JournalCandidate(
            Long journalEntryId,
            Long journalLineId,
            String entryNo,
            LocalDate entryDate,
            BigDecimal signedAmount,
            String referenceNo,
            String sourceType,
            Long sourceId
    ) {
    }

    /** Manual-match validation result for one journal entry. */
    record BankLedgerEntry(
            Long journalEntryId,
            String entryNo,
            String status,
            boolean hasBankLine,
            BigDecimal signedAmount
    ) {
    }
}
