package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.repository.FinancialStatementRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.sum;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ adapter behind the financial statements. The aggregation mirrors the trial-balance
 * projection (POSTED journal lines joined to accounts, grouped per account) but carries the
 * account's group and type so the service can roll balances up through the account_groups
 * tree in memory. {@code from} is optional so the balance sheet can aggregate without a
 * lower bound.
 */
@Repository
public class JooqFinancialStatementRepository implements FinancialStatementRepository {

    private final DSLContext dsl;

    public JooqFinancialStatementRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public List<AccountBalanceRow> accountBalances(Long organizationId, LocalDate from, LocalDate to) {
        Condition condition = field("j.organization_id", Long.class).eq(organizationId)
                .and(field("j.status", String.class).eq("POSTED"));
        if (from != null) {
            condition = condition.and(field("j.entry_date", LocalDate.class).ge(from));
        }
        if (to != null) {
            condition = condition.and(field("j.entry_date", LocalDate.class).le(to));
        }
        return dsl.select(
                        field("a.id", Long.class).as("account_id"),
                        field("a.code", String.class).as("account_code"),
                        field("a.name", String.class).as("account_name"),
                        field("a.account_group_id", Long.class).as("account_group_id"),
                        field("a.account_type", String.class).as("account_type"),
                        sum(field("l.debit", BigDecimal.class)).as("total_debit"),
                        sum(field("l.credit", BigDecimal.class)).as("total_credit"))
                .from(table("journal_entry_lines").as("l"))
                .join(table("journal_entries").as("j"))
                .on(field("j.id", Long.class).eq(field("l.journal_entry_id", Long.class)))
                .join(table("accounts").as("a"))
                .on(field("a.id", Long.class).eq(field("l.account_id", Long.class)))
                .where(condition)
                .groupBy(field("a.id", Long.class), field("a.code", String.class), field("a.name", String.class),
                        field("a.account_group_id", Long.class), field("a.account_type", String.class))
                .orderBy(field("a.code", String.class).asc())
                .fetch(r -> new AccountBalanceRow(
                        r.get("account_id", Long.class),
                        r.get("account_code", String.class),
                        r.get("account_name", String.class),
                        r.get("account_group_id", Long.class),
                        r.get("account_type", String.class),
                        JooqAccountingSupport.money(r.get("total_debit", BigDecimal.class)),
                        JooqAccountingSupport.money(r.get("total_credit", BigDecimal.class))));
    }

    @Override
    public List<GroupRow> accountGroups(Long organizationId) {
        return dsl.select(
                        field("id", Long.class).as("group_id"),
                        field("parent_id", Long.class).as("parent_id"),
                        field("code", String.class).as("group_code"),
                        field("name", String.class).as("group_name"))
                .from(table("account_groups"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("code", String.class).asc())
                .fetch(r -> new GroupRow(r.get("group_id", Long.class), r.get("parent_id", Long.class),
                        r.get("group_code", String.class), r.get("group_name", String.class)));
    }
}
