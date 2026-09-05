package com.none.erp.accounting.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Persistence port for the accounting-side purchase posting flow. Implemented by a jOOQ
 * adapter; reads the purchasing-owned purchase_ledger_mappings configuration table and writes
 * ONLY accounting-owned tables (journal_entries, journal_entry_lines, accounts_payable).
 */
public interface PurchasePostingRepository {

    Optional<PurchaseLedgerMapping> findLedgerMapping(Long organizationId);

    boolean accountIsActive(Long accountId, Long organizationId);

    long insertJournalEntry(PurchaseJournalHeader header);

    long insertJournalLine(long entryId, long accountId, BigDecimal debit, BigDecimal credit,
                           Long partyId, String referenceNo);

    void insertPayable(SubLedgerMovement movement);

    /** Account mapping configuration consumed for purchase posting. */
    record PurchaseLedgerMapping(Long inventoryAccountId, Long inputCgstAccountId, Long inputSgstAccountId,
                                 Long inputIgstAccountId, Long inputCessAccountId, Long payableAccountId) { }

    /** Header payload for the purchase journal entry. */
    record PurchaseJournalHeader(Long organizationId, Long storeId, String entryNo, LocalDate entryDate,
                                 String sourceType, Long sourceId, String narration, String status,
                                 OffsetDateTime postedAt) { }

    /** Accounts-payable sub-ledger movement for the posted purchase document. */
    record SubLedgerMovement(Long organizationId, Long supplierId, long journalEntryLineId, String documentType, Long documentId,
                             BigDecimal debit, BigDecimal credit, BigDecimal balance, LocalDate dueDate) { }
}
