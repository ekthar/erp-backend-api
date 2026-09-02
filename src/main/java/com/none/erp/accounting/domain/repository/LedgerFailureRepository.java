package com.none.erp.accounting.domain.repository;

/**
 * Durable failure markers for accounting AFTER_COMMIT event listeners. When a ledger posting
 * fails after the source transaction has already committed, the exception cannot roll the
 * source document back and rethrowing only surfaces an error for a successfully committed
 * entity. Instead, listeners record a {@code ledger_failures} row that reconciliation can
 * inspect and re-drive.
 */
public interface LedgerFailureRepository {

    /**
     * Records one posting failure. Implementations must not throw: a failure to record the
     * failure marker must never mask the original posting error already logged by the caller.
     */
    void record(Long organizationId, String aggregateType, Long aggregateId,
                String eventType, String errorMessage);
}
