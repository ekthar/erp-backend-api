package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.enums.JournalEntryStatus;
import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.Account;
import com.none.erp.accounting.domain.model.AccountGroup;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.model.PostingRule;
import com.none.erp.accounting.domain.model.SubLedgerRow;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.sum;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ plain-DSL adapter for the accounting persistence port.
 *
 * <p>Every query targets ONLY accounting-owned tables (account_groups, accounts,
 * posting_rules, journal_entries, journal_entry_lines, accounts_receivable,
 * accounts_payable), enforcing the module boundary at the persistence seam.</p>
 */
@Repository
public class JooqAccountingRepository implements AccountingRepository {

    private final DSLContext dsl;

    public JooqAccountingRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    // --- Account groups -------------------------------------------------------

    @Override
    public boolean existsGroupCode(String code, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("account_groups"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("code", String.class).eq(code)));
    }

    @Override
    public boolean existsGroupId(Long id, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("account_groups"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)));
    }

    @Override
    public Optional<AccountGroup> findGroup(Long id, Long organizationId) {
        Record row = dsl.select().from(table("account_groups"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapGroup);
    }

    @Override
    public List<AccountGroup> listGroups(Long organizationId, int limit, int offset) {
        return dsl.select().from(table("account_groups"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .orderBy(field("code", String.class).asc())
                .limit(limit).offset(offset)
                .fetch().map(this::mapGroup);
    }

    @Override
    public long countGroups(Long organizationId) {
        Long count = dsl.selectCount().from(table("account_groups"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public AccountGroup createGroup(AccountGroup g) {
        try {
            Record inserted = dsl.insertInto(table("account_groups"))
                    .set(field("organization_id"), g.getOrganizationId())
                    .set(field("parent_id"), g.getParentId())
                    .set(field("code"), g.getCode())
                    .set(field("name"), g.getName())
                    .set(field("group_type"), g.getGroupType())
                    .set(field("is_system"), g.isSystem())
                    .set(field("is_active"), g.isActive())
                    .set(field("version"), g.getVersion())
                    .set(field("created_at"), g.getCreatedAt())
                    .set(field("updated_at"), g.getUpdatedAt())
                    .set(field("created_by"), g.getCreatedBy())
                    .set(field("updated_by"), g.getUpdatedBy())
                    .returning().fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Account group insert returned no row");
            }
            return mapGroup(inserted);
        } catch (DataAccessException ex) {
            if (isUniqueViolation(ex)) {
                throw new AccountingExceptions.AlreadyExists(g.getCode());
            }
            throw ex;
        }
    }

    @Override
    public Optional<AccountGroup> updateGroup(AccountGroup g, Long expectedVersion) {
        int updated = dsl.update(table("account_groups"))
                .set(field("parent_id"), g.getParentId())
                .set(field("name"), g.getName())
                .set(field("group_type"), g.getGroupType())
                .set(field("is_active"), g.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), g.getUpdatedAt())
                .set(field("updated_by"), g.getUpdatedBy())
                .where(field("id", Long.class).eq(g.getId()))
                .and(field("organization_id", Long.class).eq(g.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findGroup(g.getId(), g.getOrganizationId()) : Optional.empty();
    }

    // --- Accounts -------------------------------------------------------------

    @Override
    public boolean existsAccountCode(String code, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("accounts"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("code", String.class).eq(code)));
    }

    @Override
    public Optional<Account> findAccount(Long id, Long organizationId) {
        Record row = dsl.select().from(table("accounts"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapAccount);
    }

    @Override
    public List<Account> listAccounts(Long organizationId, int limit, int offset) {
        return dsl.select().from(table("accounts"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .orderBy(field("code", String.class).asc())
                .limit(limit).offset(offset)
                .fetch().map(this::mapAccount);
    }

    @Override
    public long countAccounts(Long organizationId) {
        Long count = dsl.selectCount().from(table("accounts"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public Account createAccount(Account a) {
        try {
            Record inserted = dsl.insertInto(table("accounts"))
                    .set(field("organization_id"), a.getOrganizationId())
                    .set(field("account_group_id"), a.getAccountGroupId())
                    .set(field("code"), a.getCode())
                    .set(field("name"), a.getName())
                    .set(field("account_type"), a.getAccountType())
                    .set(field("currency"), a.getCurrency())
                    .set(field("is_control_account"), a.isControlAccount())
                    .set(field("is_active"), a.isActive())
                    .set(field("version"), a.getVersion())
                    .set(field("created_at"), a.getCreatedAt())
                    .set(field("updated_at"), a.getUpdatedAt())
                    .set(field("created_by"), a.getCreatedBy())
                    .set(field("updated_by"), a.getUpdatedBy())
                    .returning().fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Account insert returned no row");
            }
            return mapAccount(inserted);
        } catch (DataAccessException ex) {
            if (isUniqueViolation(ex)) {
                throw new AccountingExceptions.AlreadyExists(a.getCode());
            }
            throw ex;
        }
    }

    @Override
    public Optional<Account> updateAccount(Account a, Long expectedVersion) {
        int updated = dsl.update(table("accounts"))
                .set(field("account_group_id"), a.getAccountGroupId())
                .set(field("name"), a.getName())
                .set(field("is_control_account"), a.isControlAccount())
                .set(field("is_active"), a.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), a.getUpdatedAt())
                .set(field("updated_by"), a.getUpdatedBy())
                .where(field("id", Long.class).eq(a.getId()))
                .and(field("organization_id", Long.class).eq(a.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findAccount(a.getId(), a.getOrganizationId()) : Optional.empty();
    }

    @Override
    public boolean accountIsActive(Long accountId, Long organizationId) {
        return accountId != null && dsl.fetchExists(selectOne().from(table("accounts"))
                .where(field("id", Long.class).eq(accountId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("is_active", Boolean.class).eq(true)));
    }

    // --- Posting rules --------------------------------------------------------

    @Override
    public Optional<PostingRule> findPostingRule(Long id, Long organizationId) {
        Record row = dsl.select().from(table("posting_rules"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapRule);
    }

    @Override
    public Optional<PostingRule> findPostingRule(Long organizationId, String sourceType, String ruleKey) {
        Record row = dsl.select().from(table("posting_rules"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("source_type", String.class).eq(sourceType))
                .and(field("rule_key", String.class).eq(ruleKey))
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapRule);
    }

    @Override
    public List<PostingRule> listPostingRules(Long organizationId, String sourceType) {
        Condition condition = JooqConditions.organizationScope(field("organization_id", Long.class), organizationId);
        if (sourceType != null) {
            condition = condition.and(field("source_type", String.class).eq(sourceType));
        }
        return dsl.select().from(table("posting_rules"))
                .where(condition)
                .orderBy(field("source_type", String.class).asc(), field("rule_key", String.class).asc())
                .fetch().map(this::mapRule);
    }

    @Override
    public boolean existsPostingRule(Long organizationId, String sourceType, String ruleKey) {
        return dsl.fetchExists(selectOne().from(table("posting_rules"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("source_type", String.class).eq(sourceType))
                .and(field("rule_key", String.class).eq(ruleKey)));
    }

    @Override
    public PostingRule createPostingRule(PostingRule r) {
        try {
            Record inserted = dsl.insertInto(table("posting_rules"))
                    .set(field("organization_id"), r.getOrganizationId())
                    .set(field("source_type"), r.getSourceType())
                    .set(field("rule_key"), r.getRuleKey())
                    .set(field("account_id"), r.getAccountId())
                    .set(field("is_active"), r.isActive())
                    .set(field("version"), r.getVersion())
                    .set(field("created_at"), r.getCreatedAt())
                    .set(field("updated_at"), r.getUpdatedAt())
                    .set(field("created_by"), r.getCreatedBy())
                    .set(field("updated_by"), r.getUpdatedBy())
                    .returning().fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Posting rule insert returned no row");
            }
            return mapRule(inserted);
        } catch (DataAccessException ex) {
            if (isUniqueViolation(ex)) {
                throw new AccountingExceptions.AlreadyExists(r.getSourceType() + "/" + r.getRuleKey());
            }
            throw ex;
        }
    }

    @Override
    public Optional<PostingRule> updatePostingRule(PostingRule r, Long expectedVersion) {
        int updated = dsl.update(table("posting_rules"))
                .set(field("account_id"), r.getAccountId())
                .set(field("is_active"), r.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), r.getUpdatedAt())
                .set(field("updated_by"), r.getUpdatedBy())
                .where(field("id", Long.class).eq(r.getId()))
                .and(field("organization_id", Long.class).eq(r.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findPostingRule(r.getId(), r.getOrganizationId()) : Optional.empty();
    }

    // --- Journal entries ------------------------------------------------------

    @Override
    public Optional<JournalEntry> findPostedSourceEntry(Long organizationId, String sourceType, Long sourceId) {
        Record header = dsl.select().from(table("journal_entries"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("source_type", String.class).eq(sourceType))
                .and(field("source_id", Long.class).eq(sourceId))
                .and(field("status", String.class).eq(JournalEntryStatus.POSTED.code()))
                .orderBy(field("id", Long.class).asc())
                .limit(1)
                .fetchOne();
        return Optional.ofNullable(header).map(this::mapEntryWithLines);
    }

    @Override
    public Optional<JournalEntry> findJournalEntry(Long id, Long organizationId) {
        Record header = dsl.select().from(table("journal_entries"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne();
        return Optional.ofNullable(header).map(this::mapEntryWithLines);
    }

    @Override
    public List<JournalEntry> listJournalEntries(Long organizationId, int limit, int offset) {
        return dsl.select().from(table("journal_entries"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .orderBy(field("id", Long.class).desc())
                .limit(limit).offset(offset)
                .fetch().map(this::mapEntryWithLines);
    }

    @Override
    public long countJournalEntries(Long organizationId) {
        Long count = dsl.selectCount().from(table("journal_entries"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public JournalEntry saveJournalEntry(JournalEntry entry) {
        Record header;
        try {
            header = dsl.insertInto(table("journal_entries"))
                    .set(field("organization_id"), entry.getOrganizationId())
                    .set(field("store_id"), entry.getStoreId())
                    .set(field("entry_no"), entry.getEntryNo())
                    .set(field("entry_date"), entry.getEntryDate())
                    .set(field("source_type"), entry.getSourceType())
                    .set(field("source_id"), entry.getSourceId())
                    .set(field("narration"), entry.getNarration())
                    .set(field("status"), entry.getStatus())
                    .set(field("posted_at"), entry.getPostedAt())
                    .returning(field("id", Long.class)).fetchOne();
        } catch (DataAccessException ex) {
            // The partial unique index on (organization_id, source_type, source_id) WHERE
            // status = 'POSTED' is the authoritative idempotency backstop: a concurrent
            // delivery that raced past the application-level guard lands here. Re-fetch the
            // entry the winning transaction posted and return it instead of double-posting.
            JournalEntry winner = reFetchPostedSourceOnConflict(entry, ex);
            if (winner != null) {
                return winner;
            }
            throw ex;
        }
        if (header == null) {
            throw new IllegalStateException("Journal entry was not created");
        }
        Long entryId = header.get(field("id", Long.class));
        entry.setId(entryId);
        for (JournalEntry.Line line : entry.getLines()) {
            Record inserted = dsl.insertInto(table("journal_entry_lines"))
                    .set(field("journal_entry_id"), entryId)
                    .set(field("account_id"), line.getAccountId())
                    .set(field("debit"), line.getDebit())
                    .set(field("credit"), line.getCredit())
                    .set(field("party_id"), line.getPartyId())
                    .set(field("cost_center_id"), line.getCostCenterId())
                    .set(field("reference_no"), line.getReferenceNo())
                    .set(field("narration"), line.getNarration())
                    .returning(field("id", Long.class)).fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Journal line was not created");
            }
            line.setId(inserted.get(field("id", Long.class)));
        }
        return entry;
    }

    // --- Sub-ledgers (AR/AP) --------------------------------------------------

    @Override
    public List<SubLedgerRow> listReceivables(Long organizationId, int limit, int offset) {
        return subLedgerList("accounts_receivable", "customer_id", organizationId, limit, offset);
    }

    @Override
    public long countReceivables(Long organizationId) {
        return subLedgerCount("accounts_receivable", organizationId);
    }

    @Override
    public List<SubLedgerRow> receivablesForParty(Long organizationId, Long customerId) {
        return subLedgerForParty("accounts_receivable", "customer_id", organizationId, customerId);
    }

    @Override
    public List<SubLedgerRow> receivablesAsOf(Long organizationId, LocalDate asOfDate) {
        return subLedgerAsOf("accounts_receivable", "customer_id", organizationId, asOfDate);
    }

    @Override
    public List<SubLedgerRow> listPayables(Long organizationId, int limit, int offset) {
        return subLedgerList("accounts_payable", "supplier_id", organizationId, limit, offset);
    }

    @Override
    public long countPayables(Long organizationId) {
        return subLedgerCount("accounts_payable", organizationId);
    }

    @Override
    public List<SubLedgerRow> payablesForParty(Long organizationId, Long supplierId) {
        return subLedgerForParty("accounts_payable", "supplier_id", organizationId, supplierId);
    }

    @Override
    public List<SubLedgerRow> payablesAsOf(Long organizationId, LocalDate asOfDate) {
        return subLedgerAsOf("accounts_payable", "supplier_id", organizationId, asOfDate);
    }

    // --- Trial balance --------------------------------------------------------

    @Override
    public List<TrialBalanceRow> trialBalance(Long organizationId, LocalDate from, LocalDate to) {
        return dsl.select(
                        field("a.id", Long.class), field("a.code", String.class), field("a.name", String.class),
                        sum(field("l.debit", BigDecimal.class)).as("total_debit"),
                        sum(field("l.credit", BigDecimal.class)).as("total_credit"))
                .from(table("journal_entry_lines").as("l"))
                .join(table("journal_entries").as("j")).on(field("j.id", Long.class).eq(field("l.journal_entry_id", Long.class)))
                .join(table("accounts").as("a")).on(field("a.id", Long.class).eq(field("l.account_id", Long.class)))
                .where(JooqConditions.organizationScope(field("j.organization_id", Long.class), organizationId))
                .and(field("j.status", String.class).eq("POSTED"))
                .and(field("j.entry_date", LocalDate.class).between(from, to))
                .groupBy(field("a.id", Long.class), field("a.code", String.class), field("a.name", String.class))
                .orderBy(field("a.code", String.class))
                .fetch(r -> new TrialBalanceRow(r.get("id", Long.class), r.get("code", String.class),
                        r.get("name", String.class), money(r.get("total_debit", BigDecimal.class)),
                        money(r.get("total_credit", BigDecimal.class))));
    }

    // --- Sub-ledger helpers ---------------------------------------------------

    private List<SubLedgerRow> subLedgerList(String tableName, String partyColumn, Long organizationId, int limit, int offset) {
        return dsl.select().from(table(tableName))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .orderBy(field("id", Long.class).desc())
                .limit(limit).offset(offset)
                .fetch().map(r -> mapSubLedger(r, partyColumn));
    }

    private long subLedgerCount(String tableName, Long organizationId) {
        Long count = dsl.selectCount().from(table(tableName))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    private List<SubLedgerRow> subLedgerForParty(String tableName, String partyColumn, Long organizationId, Long partyId) {
        return dsl.select().from(table(tableName))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field(partyColumn, Long.class).eq(partyId))
                .orderBy(field("id", Long.class).asc())
                .fetch().map(r -> mapSubLedger(r, partyColumn));
    }

    /**
     * Selects the sub-ledger movements that existed as of {@code asOfDate}.
     *
     * <p>Point-in-time correctness rests on the AR/AP write model: each row is an
     * append-only movement bound one-to-one to a {@code journal_entry_line}, and its
     * {@code balance} column stores that movement's immutable per-row impact
     * ({@code debit - credit}) at posting time. Rows are never mutated in place - a
     * settlement or reversal is itself a new append-only movement (an offsetting
     * credit/debit row). Therefore summing the immutable per-row balances of all rows
     * created on or before {@code asOfDate} yields the true position as it stood then,
     * without needing a historical balance snapshot.</p>
     *
     * <p>The upper bound uses {@code created_at <= asOfDate + 1 day} at the UTC day
     * boundary. AR/AP carries no explicit posting/as-of timestamp beyond
     * {@code created_at}, so for organizations whose local day boundary differs from UTC
     * this can include or drop movements recorded within a day of midnight. This is an
     * intentional, documented approximation for the read model; a future as-of ledger
     * snapshot (landing with settlement) can refine it to the organization's zone.</p>
     */
    private List<SubLedgerRow> subLedgerAsOf(String tableName, String partyColumn, Long organizationId, LocalDate asOfDate) {
        return dsl.select().from(table(tableName))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("created_at", OffsetDateTime.class).le(asOfDate.plusDays(1).atStartOfDay().atOffset(java.time.ZoneOffset.UTC)))
                .orderBy(field("id", Long.class).asc())
                .fetch().map(r -> mapSubLedger(r, partyColumn));
    }

    // --- Row mappers ----------------------------------------------------------

    private AccountGroup mapGroup(Record row) {
        return new AccountGroup(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get("parent_id", Long.class), row.get("code", String.class), row.get("name", String.class),
                row.get("group_type", String.class), Boolean.TRUE.equals(row.get("is_system", Boolean.class)),
                Boolean.TRUE.equals(row.get("is_active", Boolean.class)), row.get("version", Long.class),
                row.get("created_at", OffsetDateTime.class), row.get("updated_at", OffsetDateTime.class),
                row.get("created_by", Long.class), row.get("updated_by", Long.class));
    }

    private Account mapAccount(Record row) {
        return new Account(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get("account_group_id", Long.class), row.get("code", String.class), row.get("name", String.class),
                row.get("account_type", String.class), row.get("currency", String.class),
                Boolean.TRUE.equals(row.get("is_control_account", Boolean.class)),
                Boolean.TRUE.equals(row.get("is_active", Boolean.class)), row.get("version", Long.class),
                row.get("created_at", OffsetDateTime.class), row.get("updated_at", OffsetDateTime.class),
                row.get("created_by", Long.class), row.get("updated_by", Long.class));
    }

    private PostingRule mapRule(Record row) {
        return new PostingRule(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get("source_type", String.class), row.get("rule_key", String.class),
                row.get("account_id", Long.class), Boolean.TRUE.equals(row.get("is_active", Boolean.class)),
                row.get("version", Long.class), row.get("created_at", OffsetDateTime.class),
                row.get("updated_at", OffsetDateTime.class), row.get("created_by", Long.class),
                row.get("updated_by", Long.class));
    }

    private JournalEntry mapEntryWithLines(Record header) {
        JournalEntry entry = new JournalEntry(header.get("organization_id", Long.class),
                header.get("store_id", Long.class), header.get("entry_date", LocalDate.class),
                header.get("source_type", String.class), header.get("source_id", Long.class),
                header.get("narration", String.class), header.get("status", String.class));
        entry.setId(header.get("id", Long.class));
        entry.setEntryNo(header.get("entry_no", String.class));
        entry.setPostedAt(header.get("posted_at", OffsetDateTime.class));
        dsl.select().from(table("journal_entry_lines"))
                .where(field("journal_entry_id", Long.class).eq(entry.getId()))
                .orderBy(field("id", Long.class).asc())
                .fetch().forEach(line -> {
                    JournalEntry.Line mapped = new JournalEntry.Line(line.get("account_id", Long.class),
                            money(line.get("debit", BigDecimal.class)), money(line.get("credit", BigDecimal.class)),
                            line.get("party_id", Long.class), line.get("cost_center_id", Long.class),
                            line.get("reference_no", String.class), line.get("narration", String.class));
                    mapped.setId(line.get("id", Long.class));
                    entry.addLine(mapped);
                });
        return entry;
    }

    private SubLedgerRow mapSubLedger(Record row, String partyColumn) {
        return new SubLedgerRow(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get(partyColumn, Long.class), row.get("document_type", String.class),
                row.get("document_id", Long.class), money(row.get("debit", BigDecimal.class)),
                money(row.get("credit", BigDecimal.class)), money(row.get("balance", BigDecimal.class)),
                row.get("due_date", LocalDate.class));
    }

    private BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * On a unique-violation while inserting a sourced journal header, re-fetches the
     * already-posted entry for that source so a concurrent duplicate delivery converges
     * on the winning entry rather than failing. Returns {@code null} when the violation
     * is not the source idempotency index or the entry cannot be located.
     */
    private JournalEntry reFetchPostedSourceOnConflict(JournalEntry entry, DataAccessException ex) {
        if (!isUniqueViolation(ex) || entry.getSourceId() == null) {
            return null;
        }
        return findPostedSourceEntry(entry.getOrganizationId(), entry.getSourceType(), entry.getSourceId())
                .orElse(null);
    }

    private boolean isUniqueViolation(DataAccessException ex) {
        SQLException sql = findSqlException(ex);
        return sql != null && "23505".equals(sql.getSQLState());
    }

    private SQLException findSqlException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null && !(current instanceof SQLException)) {
            current = current.getCause();
        }
        return current instanceof SQLException sql ? sql : null;
    }
}
