package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.model.Account;
import com.none.erp.accounting.domain.model.AccountGroup;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.model.PostingRule;
import com.none.erp.accounting.domain.model.SubLedgerRow;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.accounting.domain.repository.TrialBalanceRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import com.none.erp.shared.domain.security.DataScopeType;

/**
 * Composite adapter delegating to the domain-focused jOOQ repositories
 * (groups, accounts, posting rules, journal entries, sub-ledgers). Exists so consumers
 * of the wide {@link AccountingRepository} port keep a single injection point.
 */
@Repository
public class JooqAccountingRepository implements AccountingRepository {

    private final JooqAccountGroupRepository groups;
    private final JooqAccountRepository accounts;
    private final JooqPostingRuleRepository postingRules;
    private final JooqJournalEntryRepository journalEntries;
    private final JooqSubLedgerRepository subLedgers;

    public JooqAccountingRepository(JooqAccountGroupRepository groups,
                                    JooqAccountRepository accounts,
                                    JooqPostingRuleRepository postingRules,
                                    JooqJournalEntryRepository journalEntries,
                                    JooqSubLedgerRepository subLedgers) {
        this.groups = groups;
        this.accounts = accounts;
        this.postingRules = postingRules;
        this.journalEntries = journalEntries;
        this.subLedgers = subLedgers;
    }

    // --- Account groups -------------------------------------------------------

    @Override
    public boolean existsGroupCode(String code, Long organizationId) {
        return groups.existsGroupCode(code, organizationId);
    }

    @Override
    public boolean existsGroupId(Long id, Long organizationId) {
        return groups.existsGroupId(id, organizationId);
    }

    @Override
    public Optional<AccountGroup> findGroup(Long id, Long organizationId) {
        return groups.findGroup(id, organizationId);
    }

    @Override
    public List<AccountGroup> listGroups(Long organizationId, int limit, int offset, DataScopeType scope) {
        return groups.listGroups(organizationId, limit, offset, scope);
    }

    @Override
    public long countGroups(Long organizationId, DataScopeType scope) {
        return groups.countGroups(organizationId, scope);
    }

    @Override
    public AccountGroup createGroup(AccountGroup group) {
        return groups.createGroup(group);
    }

    @Override
    public Optional<AccountGroup> updateGroup(AccountGroup group, Long expectedVersion) {
        return groups.updateGroup(group, expectedVersion);
    }

    @Override
    public boolean hasChildGroups(Long id, Long organizationId) {
        return groups.hasChildGroups(id, organizationId);
    }

    @Override
    public boolean hasAccounts(Long id, Long organizationId) {
        return groups.hasAccounts(id, organizationId);
    }

    @Override
    public boolean deleteGroup(Long id, Long organizationId) {
        return groups.deleteGroup(id, organizationId);
    }

    // --- Accounts -------------------------------------------------------------

    @Override
    public boolean existsAccountCode(String code, Long organizationId) {
        return accounts.existsAccountCode(code, organizationId);
    }

    @Override
    public Optional<Account> findAccount(Long id, Long organizationId) {
        return accounts.findAccount(id, organizationId);
    }

    @Override
    public List<Account> listAccounts(Long organizationId, int limit, int offset) {
        return accounts.listAccounts(organizationId, limit, offset);
    }

    @Override
    public long countAccounts(Long organizationId) {
        return accounts.countAccounts(organizationId);
    }

    @Override
    public Account createAccount(Account account) {
        return accounts.createAccount(account);
    }

    @Override
    public Optional<Account> updateAccount(Account account, Long expectedVersion) {
        return accounts.updateAccount(account, expectedVersion);
    }

    @Override
    public boolean accountIsActive(Long accountId, Long organizationId) {
        return accounts.accountIsActive(accountId, organizationId);
    }

    @Override
    public boolean hasPostedJournalLines(Long accountId, Long organizationId) {
        return accounts.hasPostedJournalLines(accountId, organizationId);
    }

    @Override
    public boolean deleteAccount(Long id, Long organizationId) {
        return accounts.deleteAccount(id, organizationId);
    }

    // --- Posting rules --------------------------------------------------------

    @Override
    public Optional<PostingRule> findPostingRule(Long id, Long organizationId) {
        return postingRules.findPostingRule(id, organizationId);
    }

    @Override
    public Optional<PostingRule> findPostingRule(Long organizationId, String sourceType, String ruleKey) {
        return postingRules.findPostingRule(organizationId, sourceType, ruleKey);
    }

    @Override
    public List<PostingRule> listPostingRules(Long organizationId, String sourceType) {
        return postingRules.listPostingRules(organizationId, sourceType);
    }

    @Override
    public boolean existsPostingRule(Long organizationId, String sourceType, String ruleKey) {
        return postingRules.existsPostingRule(organizationId, sourceType, ruleKey);
    }

    @Override
    public PostingRule createPostingRule(PostingRule rule) {
        return postingRules.createPostingRule(rule);
    }

    @Override
    public Optional<PostingRule> updatePostingRule(PostingRule rule, Long expectedVersion) {
        return postingRules.updatePostingRule(rule, expectedVersion);
    }

    // --- Journal entries ------------------------------------------------------

    @Override
    public Optional<JournalEntry> findPostedSourceEntry(Long organizationId, String sourceType, Long sourceId) {
        return journalEntries.findPostedSourceEntry(organizationId, sourceType, sourceId);
    }

    @Override
    public Optional<JournalEntry> findJournalEntry(Long id, Long organizationId) {
        return journalEntries.findJournalEntry(id, organizationId);
    }

    @Override
    public List<JournalEntry> listJournalEntries(Long organizationId, int limit, int offset) {
        return journalEntries.listJournalEntries(organizationId, limit, offset);
    }

    @Override
    public List<JournalEntry> listJournalEntriesAfter(Long organizationId, Long afterId, int limit) {
        return journalEntries.listJournalEntriesAfter(organizationId, afterId, limit);
    }

    @Override
    public long countJournalEntries(Long organizationId) {
        return journalEntries.countJournalEntries(organizationId);
    }

    @Override
    public JournalEntry saveJournalEntry(JournalEntry entry) {
        return journalEntries.saveJournalEntry(entry);
    }

    // --- Sub-ledgers (AR/AP) --------------------------------------------------

    @Override
    public List<SubLedgerRow> listReceivables(Long organizationId, int limit, int offset) {
        return subLedgers.listReceivables(organizationId, limit, offset);
    }

    @Override
    public long countReceivables(Long organizationId) {
        return subLedgers.countReceivables(organizationId);
    }

    @Override
    public List<SubLedgerRow> receivablesForParty(Long organizationId, Long customerId) {
        return subLedgers.receivablesForParty(organizationId, customerId);
    }

    @Override
    public List<SubLedgerRow> receivablesAsOf(Long organizationId, LocalDate asOfDate) {
        return subLedgers.receivablesAsOf(organizationId, asOfDate);
    }

    @Override
    public List<SubLedgerRow> listPayables(Long organizationId, int limit, int offset) {
        return subLedgers.listPayables(organizationId, limit, offset);
    }

    @Override
    public long countPayables(Long organizationId) {
        return subLedgers.countPayables(organizationId);
    }

    @Override
    public List<SubLedgerRow> payablesForParty(Long organizationId, Long supplierId) {
        return subLedgers.payablesForParty(organizationId, supplierId);
    }

    @Override
    public List<SubLedgerRow> payablesAsOf(Long organizationId, LocalDate asOfDate) {
        return subLedgers.payablesAsOf(organizationId, asOfDate);
    }

    // --- Trial balance --------------------------------------------------------

    @Override
    public List<TrialBalanceRepository.TrialBalanceRow> trialBalance(Long organizationId, LocalDate from, LocalDate to) {
        return journalEntries.trialBalance(organizationId, from, to);
    }
}
