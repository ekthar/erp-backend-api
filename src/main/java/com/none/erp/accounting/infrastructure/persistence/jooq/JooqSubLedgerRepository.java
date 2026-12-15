package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.model.SubLedgerRow;
import com.none.erp.accounting.domain.repository.SubLedgerRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSubLedgerRepository implements SubLedgerRepository {

    private final DSLContext dsl;

    public JooqSubLedgerRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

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
                .and(field("created_at", OffsetDateTime.class).le(asOfDate.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC)))
                .orderBy(field("id", Long.class).asc())
                .fetch().map(r -> mapSubLedger(r, partyColumn));
    }

    private SubLedgerRow mapSubLedger(Record row, String partyColumn) {
        return new SubLedgerRow(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get(partyColumn, Long.class), row.get("document_type", String.class),
                row.get("document_id", Long.class), JooqAccountingSupport.money(row.get("debit", java.math.BigDecimal.class)),
                JooqAccountingSupport.money(row.get("credit", java.math.BigDecimal.class)),
                JooqAccountingSupport.money(row.get("balance", java.math.BigDecimal.class)),
                row.get("due_date", LocalDate.class));
    }
}
