package com.none.erp.bankrecon.infrastructure.persistence.jooq;

import com.none.erp.bankrecon.domain.model.BankStatementLine;
import com.none.erp.bankrecon.domain.repository.BankStatementLineRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ implementation over the V562 bank_statement_lines table. Matched /
 * posted journal entry ids deliberately carry no FK (journal_entries is
 * accounting-owned).
 */
@Repository
public class JooqBankStatementLineRepository implements BankStatementLineRepository {

    private static final Table<Record> LINES = table("bank_statement_lines");

    private final DSLContext dsl;

    public JooqBankStatementLineRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public List<BankStatementLine> insertAll(Long organizationId, Long statementId,
                                             List<BankStatementLine> lines) {
        OffsetDateTime now = OffsetDateTime.now();
        for (BankStatementLine line : lines) {
            Record inserted = dsl.insertInto(LINES)
                    .set(field("organization_id", Long.class), organizationId)
                    .set(field("statement_id", Long.class), statementId)
                    .set(field("line_no", Integer.class), line.getLineNo())
                    .set(field("value_date", java.time.LocalDate.class), line.getValueDate())
                    .set(field("description", String.class), line.getDescription())
                    .set(field("reference_no", String.class), line.getReferenceNo())
                    .set(field("amount", java.math.BigDecimal.class), line.getAmount())
                    .set(field("match_status", String.class), BankStatementLine.MATCH_UNMATCHED)
                    .set(field("version", Long.class), 0L)
                    .set(field("created_by", Long.class), line.getCreatedBy())
                    .set(field("updated_by", Long.class), line.getUpdatedBy())
                    .set(field("created_at", OffsetDateTime.class), now)
                    .set(field("updated_at", OffsetDateTime.class), now)
                    .returningResult(field("id", Long.class))
                    .fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Bank statement line insert returned no row");
            }
            line.setId(inserted.get(field("id", Long.class)));
            line.setOrganizationId(organizationId);
            line.setStatementId(statementId);
            line.setCreatedAt(now);
            line.setUpdatedAt(now);
        }
        return lines;
    }

    @Override
    public Optional<BankStatementLine> findById(Long id, Long organizationId) {
        return dsl.select()
                .from(LINES)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(JooqBankStatementLineRepository::mapLine);
    }

    @Override
    public List<BankStatementLine> findByStatementId(Long statementId, Long organizationId) {
        return dsl.select()
                .from(LINES)
                .where(field("statement_id", Long.class).eq(statementId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("line_no", Integer.class).asc())
                .fetch(JooqBankStatementLineRepository::mapLine);
    }

    @Override
    public Optional<BankStatementLine> updateMatch(Long id, Long organizationId, String matchType,
                                                   Long matchedJournalEntryId, Long matchedBy,
                                                   Long expectedVersion) {
        OffsetDateTime now = OffsetDateTime.now();
        int updated = dsl.update(LINES)
                .set(field("match_status", String.class), BankStatementLine.MATCH_MATCHED)
                .set(field("match_type", String.class), matchType)
                .set(field("matched_journal_entry_id", Long.class), matchedJournalEntryId)
                .set(field("matched_at", OffsetDateTime.class), now)
                .set(field("matched_by", Long.class), matchedBy)
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_by", Long.class), matchedBy)
                .set(field("updated_at", OffsetDateTime.class), now)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findById(id, organizationId) : Optional.empty();
    }

    @Override
    public Optional<BankStatementLine> markPosted(Long id, Long organizationId,
                                                  Long postedJournalEntryId, Long matchedBy,
                                                  Long expectedVersion) {
        OffsetDateTime now = OffsetDateTime.now();
        int updated = dsl.update(LINES)
                .set(field("match_status", String.class), BankStatementLine.MATCH_MATCHED)
                .set(field("match_type", String.class), BankStatementLine.TYPE_POSTED)
                .set(field("matched_journal_entry_id", Long.class), postedJournalEntryId)
                .set(field("posted_journal_entry_id", Long.class), postedJournalEntryId)
                .set(field("matched_at", OffsetDateTime.class), now)
                .set(field("matched_by", Long.class), matchedBy)
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_by", Long.class), matchedBy)
                .set(field("updated_at", OffsetDateTime.class), now)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findById(id, organizationId) : Optional.empty();
    }

    @Override
    public Optional<BankStatementLine> clearMatch(Long id, Long organizationId, Long updatedBy,
                                                  Long expectedVersion) {
        OffsetDateTime now = OffsetDateTime.now();
        int updated = dsl.update(LINES)
                .set(field("match_status", String.class), BankStatementLine.MATCH_UNMATCHED)
                .set(field("match_type", String.class), (String) null)
                .set(field("matched_journal_entry_id", Long.class), (Long) null)
                .set(field("matched_at", OffsetDateTime.class), (OffsetDateTime) null)
                .set(field("matched_by", Long.class), (Long) null)
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_by", Long.class), updatedBy)
                .set(field("updated_at", OffsetDateTime.class), now)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findById(id, organizationId) : Optional.empty();
    }

    @Override
    public Optional<BankStatementLine> updateStatus(Long id, Long organizationId, String matchStatus,
                                                    Long updatedBy, Long expectedVersion) {
        OffsetDateTime now = OffsetDateTime.now();
        int updated = dsl.update(LINES)
                .set(field("match_status", String.class), matchStatus)
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_by", Long.class), updatedBy)
                .set(field("updated_at", OffsetDateTime.class), now)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findById(id, organizationId) : Optional.empty();
    }

    private static BankStatementLine mapLine(Record record) {
        return new BankStatementLine(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("statement_id", Long.class),
                record.get("line_no", Integer.class),
                record.get("value_date", java.time.LocalDate.class),
                record.get("description", String.class),
                record.get("reference_no", String.class),
                record.get("amount", java.math.BigDecimal.class),
                record.get("match_status", String.class),
                record.get("matched_journal_entry_id", Long.class),
                record.get("matched_at", OffsetDateTime.class),
                record.get("matched_by", Long.class),
                record.get("match_type", String.class),
                record.get("posted_journal_entry_id", Long.class),
                record.get("version", Long.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class));
    }
}
