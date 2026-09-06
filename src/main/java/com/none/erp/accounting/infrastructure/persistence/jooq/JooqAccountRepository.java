package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.Account;
import com.none.erp.accounting.domain.repository.AccountRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqAccountRepository implements AccountRepository {

    private final DSLContext dsl;

    public JooqAccountRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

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
                    // A no-arg returning() expands to table.fields(), which is empty for a
                    // plain (untyped) table: jOOQ then skips the RETURNING clause entirely
                    // and fetchOne() returns null (HTTP 500 on POST /accounts). Return the
                    // generated id and reload the row instead.
                    .returning(field("id", Long.class)).fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Account insert returned no row");
            }
            return findAccount(inserted.get(field("id", Long.class)), a.getOrganizationId())
                    .orElseThrow(() -> new IllegalStateException("Account was not reloaded after insert"));
        } catch (DataAccessException ex) {
            if (JooqAccountingSupport.isUniqueViolation(ex)) {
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

    @Override
    public boolean hasPostedJournalLines(Long accountId, Long organizationId) {
        // Only POSTED entries block deletion: DRAFT lines are provisional and VOID entries
        // have no ledger effect, so an account touched only by those may still be removed.
        return accountId != null && dsl.fetchExists(selectOne()
                .from(table("journal_entry_lines"))
                .join(table("journal_entries"))
                .on(field("journal_entry_lines.journal_entry_id", Long.class)
                        .eq(field("journal_entries.id", Long.class)))
                .where(field("journal_entry_lines.account_id", Long.class).eq(accountId))
                .and(field("journal_entries.organization_id", Long.class).eq(organizationId))
                .and(field("journal_entries.status", String.class).eq("POSTED")));
    }

    @Override
    public boolean deleteAccount(Long id, Long organizationId) {
        return dsl.deleteFrom(table("accounts"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .execute() == 1;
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
}
