package com.none.erp.accounting.application.contract;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Accounting-owned composition seam for event-driven posting.
 *
 * <p>This is the interface that future sale/purchase/payment listeners (landing with
 * EPIC-A and EPIC-D) call to post a balanced journal entry, instead of reaching into
 * accounting tables directly. Its payloads are plain records owned by the accounting
 * module, so the contract compiles standalone on this base branch: no shared event bus
 * or event-catalog types are required.</p>
 *
 * <p>Boundary note: the payloads carry customer/supplier ids as opaque {@code partyId}
 * values supplied by the caller. The accounting module never reads customer, supplier,
 * payment or sales tables to obtain them.</p>
 */
public interface LedgerPostingContract {

    /**
     * Posts a balanced journal entry whose account ids have already been resolved.
     * Idempotent on {@code (organizationId, sourceType, sourceId)} when a source id is
     * present: a second call with an already-posted source returns the existing entry.
     *
     * @return the posted (or previously posted) journal entry id
     */
    Long postBalancedEntry(LedgerPostingCommand command);

    /**
     * A normalized, account-resolved posting request. Callers build the lines by
     * resolving semantic roles through {@code PostingRuleResolver}; the engine only
     * validates balance and account ownership/activity.
     */
    record LedgerPostingCommand(
            Long organizationId,
            Long storeId,
            LocalDate entryDate,
            String sourceType,
            Long sourceId,
            String narration,
            List<LedgerLine> lines
    ) { }

    /** A single resolved debit/credit line. Exactly one of debit/credit is positive. */
    record LedgerLine(
            Long accountId,
            BigDecimal debit,
            BigDecimal credit,
            Long partyId,
            Long costCenterId,
            String referenceNo,
            String narration
    ) { }
}
