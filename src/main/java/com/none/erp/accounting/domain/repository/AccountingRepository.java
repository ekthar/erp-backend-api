package com.none.erp.accounting.domain.repository;

/**
 * Persistence port for the accounting module, composed of domain-focused segment ports.
 * Implemented by jOOQ adapters using the module's plain-DSL style. The ports let services
 * stay lean and Mockito-testable, and they are the seam that enforces the module-boundary
 * rule: every method reads or writes ONLY accounting-owned tables.
 */
public interface AccountingRepository extends AccountGroupRepository, AccountRepository,
        PostingRuleRepository, JournalEntryRepository, SubLedgerRepository, TrialBalanceRepository {
}
