package com.none.erp.bankrecon.infrastructure.persistence.jooq;

import com.none.erp.bankrecon.domain.model.BankStatement;
import com.none.erp.bankrecon.domain.repository.BankStatementRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;
import static org.jooq.impl.DSL.trueCondition;

/**
 * jOOQ implementation over the V562 bank reconciliation tables. Enriched header
 * reads (bank account names) come from the bank_statement_report view, so this
 * module never references accounting-owned tables from Java.
 */
@Repository
public class JooqBankStatementRepository implements BankStatementRepository {

    private static final Table<Record> STATEMENTS = table("bank_statements");
    private static final Table<Record> REPORT = table("bank_statement_report");

    private final DSLContext dsl;

    public JooqBankStatementRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public BankStatement insert(BankStatement statement) {
        OffsetDateTime now = OffsetDateTime.now();
        Record inserted = dsl.insertInto(STATEMENTS)
                .set(field("organization_id", Long.class), statement.getOrganizationId())
                .set(field("bank_account_id", Long.class), statement.getBankAccountId())
                .set(field("statement_ref", String.class), statement.getStatementRef())
                .set(field("from_date", LocalDate.class), statement.getFromDate())
                .set(field("to_date", LocalDate.class), statement.getToDate())
                .set(field("imported_by", Long.class), statement.getImportedBy())
                .set(field("imported_at", OffsetDateTime.class), now)
                .set(field("status", String.class), statement.getStatus())
                .set(field("version", Long.class), 0L)
                .set(field("created_by", Long.class), statement.getCreatedBy())
                .set(field("updated_by", Long.class), statement.getUpdatedBy())
                .set(field("created_at", OffsetDateTime.class), now)
                .set(field("updated_at", OffsetDateTime.class), now)
                .returningResult(field("id", Long.class))
                .fetchOne();
        if (inserted == null) {
            throw new IllegalStateException("Bank statement insert returned no row");
        }
        statement.setId(inserted.get(field("id", Long.class)));
        statement.setImportedAt(now);
        statement.setCreatedAt(now);
        statement.setUpdatedAt(now);
        return statement;
    }

    @Override
    public Optional<BankStatement> findById(Long id, Long organizationId) {
        return dsl.select()
                .from(STATEMENTS)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(JooqBankStatementRepository::mapStatement);
    }

    @Override
    public Optional<StatementRow> findHeaderById(Long id, Long organizationId) {
        return dsl.select()
                .from(REPORT)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(JooqBankStatementRepository::mapRow);
    }

    @Override
    public boolean existsByStatementRef(Long organizationId, String statementRef) {
        return dsl.fetchExists(dsl.selectOne()
                .from(STATEMENTS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("statement_ref", String.class).eq(statementRef)));
    }

    @Override
    public long countByFilter(Long organizationId, String status, Long bankAccountId) {
        Long count = dsl.selectCount()
                .from(REPORT)
                .where(filterConditions(organizationId, status, bankAccountId))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public List<StatementRow> findByFilter(Long organizationId, String status, Long bankAccountId,
                                           int limit, int offset) {
        return dsl.select()
                .from(REPORT)
                .where(filterConditions(organizationId, status, bankAccountId))
                .orderBy(field("imported_at", OffsetDateTime.class).desc(), field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(JooqBankStatementRepository::mapRow);
    }

    @Override
    public Optional<BankStatement> updateStatus(Long id, Long organizationId, String status,
                                                Long updatedBy, Long expectedVersion) {
        int updated = dsl.update(STATEMENTS)
                .set(field("status", String.class), status)
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_by", Long.class), updatedBy)
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findById(id, organizationId) : Optional.empty();
    }

    @Override
    public boolean deleteById(Long id, Long organizationId, Long expectedVersion) {
        return dsl.deleteFrom(STATEMENTS)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute() == 1;
    }

    private Condition filterConditions(Long organizationId, String status, Long bankAccountId) {
        List<Condition> conditions = new ArrayList<>();
        conditions.add(field("organization_id", Long.class).eq(organizationId));
        if (status != null) {
            conditions.add(field("status", String.class).eq(status));
        }
        if (bankAccountId != null) {
            conditions.add(field("bank_account_id", Long.class).eq(bankAccountId));
        }
        return conditions.stream().reduce(trueCondition(), Condition::and);
    }

    private static BankStatement mapStatement(Record record) {
        return new BankStatement(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("bank_account_id", Long.class),
                record.get("statement_ref", String.class),
                record.get("from_date", LocalDate.class),
                record.get("to_date", LocalDate.class),
                record.get("imported_by", Long.class),
                record.get("imported_at", OffsetDateTime.class),
                record.get("status", String.class),
                record.get("version", Long.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class));
    }

    private static StatementRow mapRow(Record record) {
        return new StatementRow(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("bank_account_id", Long.class),
                record.get("bank_account_name", String.class),
                record.get("statement_ref", String.class),
                record.get("from_date", LocalDate.class),
                record.get("to_date", LocalDate.class),
                record.get("imported_by", Long.class),
                record.get("imported_at", OffsetDateTime.class),
                record.get("status", String.class),
                record.get("version", Long.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class));
    }
}
