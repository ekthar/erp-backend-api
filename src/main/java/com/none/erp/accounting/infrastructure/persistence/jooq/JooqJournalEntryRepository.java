package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.enums.JournalEntryStatus;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.repository.JournalEntryRepository;
import com.none.erp.accounting.domain.repository.TrialBalanceRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.sum;
import static org.jooq.impl.DSL.table;

/**
 * Journal-entry adapter. Also hosts the trial-balance projection, which aggregates posted
 * journal lines per account within the accounting module's own tables.
 */
@Repository
public class JooqJournalEntryRepository implements JournalEntryRepository, TrialBalanceRepository {

    private final DSLContext dsl;

    public JooqJournalEntryRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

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
    public List<JournalEntry> listJournalEntriesAfter(Long organizationId, Long afterId, int limit) {
        return dsl.select().from(table("journal_entries"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)
                        .and(field("id", Long.class).lt(afterId)))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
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

    @Override
    public List<TrialBalanceRow> trialBalance(Long organizationId, LocalDate from, LocalDate to) {
        return dsl.select(
                        field("a.id", Long.class).as("id"), field("a.code", String.class).as("code"),
                        field("a.name", String.class).as("name"),
                        sum(field("l.debit", BigDecimal.class)).as("total_debit"),
                        sum(field("l.credit", BigDecimal.class)).as("total_credit"))
                .from(table("journal_entry_lines").as("l"))
                .join(table("journal_entries").as("j")).on(field("j.id", Long.class).eq(field("l.journal_entry_id", Long.class)))
                .join(table("accounts").as("a")).on(field("a.id", Long.class).eq(field("l.account_id", Long.class)))
                .where(JooqConditions.organizationScope(field("j.organization_id", Long.class), organizationId))
                .and(field("j.status", String.class).eq(JournalEntryStatus.POSTED.code()))
                .and(field("j.entry_date", LocalDate.class).between(from, to))
                .groupBy(field("a.id", Long.class), field("a.code", String.class), field("a.name", String.class))
                .orderBy(field("a.code", String.class))
                .fetch(r -> new TrialBalanceRow(r.get("id", Long.class), r.get("code", String.class),
                        r.get("name", String.class), JooqAccountingSupport.money(r.get("total_debit", BigDecimal.class)),
                        JooqAccountingSupport.money(r.get("total_credit", BigDecimal.class))));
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
                            JooqAccountingSupport.money(line.get("debit", BigDecimal.class)),
                            JooqAccountingSupport.money(line.get("credit", BigDecimal.class)),
                            line.get("party_id", Long.class), line.get("cost_center_id", Long.class),
                            line.get("reference_no", String.class), line.get("narration", String.class));
                    mapped.setId(line.get("id", Long.class));
                    entry.addLine(mapped);
                });
        return entry;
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
