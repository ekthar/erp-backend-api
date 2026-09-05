package com.none.erp.accounting.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Persistence port for the accounting-side sale posting flow. Implemented by a jOOQ
 * adapter; reads the sale-owned sales_ledger_mappings configuration table and writes
 * ONLY accounting-owned tables (journal_entries, journal_entry_lines, accounts_receivable).
 */
public interface SalePostingRepository {

    Optional<SaleLedgerMapping> findLedgerMapping(Long organizationId);

    boolean existsPostedEntryForSale(Long organizationId, Long saleId);

    boolean accountIsActive(Long accountId, Long organizationId);

    long insertJournalEntry(SaleJournalHeader header);

    long insertJournalLine(long entryId, long accountId, BigDecimal debit, BigDecimal credit, String referenceNo);

    void insertReceivable(SubLedgerMovement movement);

    /** Account mapping configuration consumed for sale posting. */
    record SaleLedgerMapping(Long revenueAccountId, Long outputCgstAccountId, Long receivableAccountId) { }

    /** Header payload for the sale journal entry. */
    record SaleJournalHeader(Long organizationId, Long storeId, String entryNo, LocalDate entryDate,
                             String sourceType, Long sourceId, String narration, String status,
                             OffsetDateTime postedAt) { }

    /** Accounts-receivable sub-ledger movement for the posted sale. */
    record SubLedgerMovement(Long organizationId, Long customerId, long journalEntryLineId, String documentType, Long documentId,
                             BigDecimal debit, BigDecimal credit, BigDecimal balance, LocalDate dueDate) { }
}
