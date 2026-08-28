package com.none.erp.accounting.domain.repository;

import com.none.erp.accounting.domain.model.Account;
import com.none.erp.accounting.domain.model.AccountGroup;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.model.PostingRule;
import com.none.erp.accounting.domain.model.SubLedgerRow;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the accounting module. Implemented by a jOOQ adapter using the
 * module's plain-DSL style. The port lets services stay lean and Mockito-testable, and
 * it is the single seam that enforces the module-boundary rule: every method reads or
 * writes ONLY accounting-owned tables.
 */
public interface AccountingRepository {

    // --- Account groups -------------------------------------------------------
    boolean existsGroupCode(String code, Long organizationId);
    boolean existsGroupId(Long id, Long organizationId);
    Optional<AccountGroup> findGroup(Long id, Long organizationId);
    List<AccountGroup> listGroups(Long organizationId, int limit, int offset);
    long countGroups(Long organizationId);
    AccountGroup createGroup(AccountGroup group);
    Optional<AccountGroup> updateGroup(AccountGroup group, Long expectedVersion);

    // --- Accounts -------------------------------------------------------------
    boolean existsAccountCode(String code, Long organizationId);
    Optional<Account> findAccount(Long id, Long organizationId);
    List<Account> listAccounts(Long organizationId, int limit, int offset);
    long countAccounts(Long organizationId);
    Account createAccount(Account account);
    Optional<Account> updateAccount(Account account, Long expectedVersion);
    boolean accountIsActive(Long accountId, Long organizationId);

    // --- Posting rules --------------------------------------------------------
    Optional<PostingRule> findPostingRule(Long id, Long organizationId);
    Optional<PostingRule> findPostingRule(Long organizationId, String sourceType, String ruleKey);
    List<PostingRule> listPostingRules(Long organizationId, String sourceType);
    boolean existsPostingRule(Long organizationId, String sourceType, String ruleKey);
    PostingRule createPostingRule(PostingRule rule);
    Optional<PostingRule> updatePostingRule(PostingRule rule, Long expectedVersion);

    // --- Journal entries ------------------------------------------------------
    Optional<JournalEntry> findPostedSourceEntry(Long organizationId, String sourceType, Long sourceId);
    Optional<JournalEntry> findJournalEntry(Long id, Long organizationId);
    List<JournalEntry> listJournalEntries(Long organizationId, int limit, int offset);
    long countJournalEntries(Long organizationId);
    JournalEntry saveJournalEntry(JournalEntry entry);

    // --- Sub-ledgers (AR/AP) --------------------------------------------------
    List<SubLedgerRow> listReceivables(Long organizationId, int limit, int offset);
    long countReceivables(Long organizationId);
    List<SubLedgerRow> receivablesForParty(Long organizationId, Long customerId);
    List<SubLedgerRow> receivablesAsOf(Long organizationId, LocalDate asOfDate);

    List<SubLedgerRow> listPayables(Long organizationId, int limit, int offset);
    long countPayables(Long organizationId);
    List<SubLedgerRow> payablesForParty(Long organizationId, Long supplierId);
    List<SubLedgerRow> payablesAsOf(Long organizationId, LocalDate asOfDate);

    // --- Trial balance --------------------------------------------------------
    List<TrialBalanceRow> trialBalance(Long organizationId, LocalDate from, LocalDate to);

    /** Aggregated posted debit/credit per account for the trial balance. */
    record TrialBalanceRow(Long accountId, String code, String name,
                           java.math.BigDecimal totalDebit, java.math.BigDecimal totalCredit) { }
}
