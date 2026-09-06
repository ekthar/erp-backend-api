package com.none.erp.pdc.infrastructure.persistence.jooq;

import com.none.erp.pdc.domain.model.PdcCheque;
import com.none.erp.pdc.domain.repository.PdcChequeRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.sum;
import static org.jooq.impl.DSL.table;
import static org.jooq.impl.DSL.val;
import static org.jooq.impl.DSL.trueCondition;

/**
 * jOOQ implementation over the V552 PDC tables (pdc_cheques, pdc_reminders) and the
 * pdc_cheque_report read-model view. Enriched reads (account/party names) come from
 * the view, so this module never references accounting- or party-owned tables.
 */
@Repository
public class JooqPdcChequeRepository implements PdcChequeRepository {

    private static final Table<Record> CHEQUES = table("pdc_cheques");
    private static final Table<Record> REPORT = table("pdc_cheque_report");
    private static final Table<Record> REMINDERS = table("pdc_reminders");

    private final DSLContext dsl;

    public JooqPdcChequeRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public PdcCheque insert(PdcCheque cheque) {
        OffsetDateTime now = OffsetDateTime.now();
        Record inserted = dsl.insertInto(CHEQUES)
                .set(field("organization_id", Long.class), cheque.getOrganizationId())
                .set(field("direction", String.class), cheque.getDirection())
                .set(field("cheque_no", String.class), cheque.getChequeNo())
                .set(field("bank_account_id", Long.class), cheque.getBankAccountId())
                .set(field("counter_ledger_account_id", Long.class), cheque.getCounterLedgerAccountId())
                .set(field("party_id", Long.class), cheque.getPartyId())
                .set(field("amount", BigDecimal.class), cheque.getAmount())
                .set(field("cheque_date", LocalDate.class), cheque.getChequeDate())
                .set(field("post_date", LocalDate.class), cheque.getPostDate())
                .set(field("status", String.class), cheque.getStatus())
                .set(field("bill_no", String.class), cheque.getBillNo())
                .set(field("resubmission_of_id", Long.class), cheque.getResubmissionOfId())
                .set(field("version", Long.class), 0L)
                .set(field("created_by", Long.class), cheque.getCreatedBy())
                .set(field("updated_by", Long.class), cheque.getUpdatedBy())
                .set(field("created_at", OffsetDateTime.class), now)
                .set(field("updated_at", OffsetDateTime.class), now)
                .returningResult(field("id", Long.class))
                .fetchOne();
        if (inserted == null) {
            throw new IllegalStateException("PDC cheque insert returned no row");
        }
        cheque.setId(inserted.get(field("id", Long.class)));
        cheque.setCreatedAt(now);
        cheque.setUpdatedAt(now);
        return cheque;
    }

    @Override
    public Optional<PdcCheque> findById(Long id, Long organizationId) {
        return dsl.select()
                .from(CHEQUES)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(this::mapCheque);
    }

    @Override
    public Optional<PdcCheque> updateDetails(PdcCheque cheque, Long expectedVersion) {
        int updated = dsl.update(CHEQUES)
                .set(field("cheque_no", String.class), cheque.getChequeNo())
                .set(field("bank_account_id", Long.class), cheque.getBankAccountId())
                .set(field("counter_ledger_account_id", Long.class), cheque.getCounterLedgerAccountId())
                .set(field("party_id", Long.class), cheque.getPartyId())
                .set(field("amount", BigDecimal.class), cheque.getAmount())
                .set(field("cheque_date", LocalDate.class), cheque.getChequeDate())
                .set(field("post_date", LocalDate.class), cheque.getPostDate())
                .set(field("bill_no", String.class), cheque.getBillNo())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_by", Long.class), cheque.getUpdatedBy())
                .set(field("updated_at", OffsetDateTime.class), cheque.getUpdatedAt())
                .where(field("id", Long.class).eq(cheque.getId()))
                .and(field("organization_id", Long.class).eq(cheque.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findById(cheque.getId(), cheque.getOrganizationId()) : Optional.empty();
    }

    @Override
    public Optional<PdcCheque> updateStatus(Long id, Long organizationId, String status,
                                            String clearNarration, Long journalEntryId,
                                            OffsetDateTime clearedAt, Long updatedBy,
                                            Long expectedVersion) {
        int updated = dsl.update(CHEQUES)
                .set(field("status", String.class), status)
                .set(field("clear_narration", String.class), clearNarration)
                .set(field("journal_entry_id", Long.class), journalEntryId)
                .set(field("cleared_at", OffsetDateTime.class), clearedAt)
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
    public BigDecimal sumOpenPayments(Long organizationId, LocalDate postDate, Long excludeChequeId) {
        BigDecimal total = dsl.select(sum(field("amount", BigDecimal.class)))
                .from(CHEQUES)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("direction", String.class).eq(PdcCheque.DIRECTION_PAYMENT))
                .and(field("status", String.class).in(PdcCheque.STATUS_PENDING, PdcCheque.STATUS_CLEARED))
                .and(field("post_date", LocalDate.class).eq(postDate))
                .and(excludeChequeId == null
                        ? trueCondition()
                        : field("id", Long.class).ne(excludeChequeId))
                .fetchOne(0, BigDecimal.class);
        return total == null ? BigDecimal.ZERO : total;
    }

    @Override
    public Optional<ChequeRow> findEnrichedById(Long id, Long organizationId) {
        return dsl.select()
                .from(REPORT)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(JooqPdcChequeRepository::mapRow);
    }

    @Override
    public long countByFilter(Long organizationId, String direction, Long bankAccountId,
                              String status, LocalDate fromDate, LocalDate toDate) {
        Long count = dsl.selectCount()
                .from(REPORT)
                .where(filterConditions(organizationId, direction, bankAccountId, status, fromDate, toDate))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public List<ChequeRow> findByFilter(Long organizationId, String direction, Long bankAccountId,
                                        String status, LocalDate fromDate, LocalDate toDate,
                                        int limit, int offset) {
        return dsl.select()
                .from(REPORT)
                .where(filterConditions(organizationId, direction, bankAccountId, status, fromDate, toDate))
                .orderBy(field("post_date", LocalDate.class).desc(), field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(JooqPdcChequeRepository::mapRow);
    }

    @Override
    public int createReminders(LocalDate today, LocalDate until) {
        return dsl.insertInto(REMINDERS)
                .columns(field("cheque_id", Long.class), field("reminder_date", LocalDate.class))
                .select(dsl.select(field("id", Long.class), val(today))
                        .from(CHEQUES)
                        .where(field("status", String.class).eq(PdcCheque.STATUS_PENDING))
                        .and(field("post_date", LocalDate.class).ge(today))
                        .and(field("post_date", LocalDate.class).le(until)))
                .onConflict(field("cheque_id"), field("reminder_date"))
                .doNothing()
                .execute();
    }

    private org.jooq.Condition filterConditions(Long organizationId, String direction, Long bankAccountId,
                                                String status, LocalDate fromDate, LocalDate toDate) {
        List<org.jooq.Condition> conditions = new ArrayList<>();
        conditions.add(field("organization_id", Long.class).eq(organizationId));
        if (direction != null) {
            conditions.add(field("direction", String.class).eq(direction));
        }
        if (bankAccountId != null) {
            conditions.add(field("bank_account_id", Long.class).eq(bankAccountId));
        }
        if (status != null) {
            conditions.add(field("status", String.class).eq(status));
        }
        if (fromDate != null) {
            conditions.add(field("post_date", LocalDate.class).ge(fromDate));
        }
        if (toDate != null) {
            conditions.add(field("post_date", LocalDate.class).le(toDate));
        }
        return conditions.stream().reduce(trueCondition(), org.jooq.Condition::and);
    }

    private PdcCheque mapCheque(Record record) {
        return new PdcCheque(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("direction", String.class),
                record.get("cheque_no", String.class),
                record.get("bank_account_id", Long.class),
                record.get("counter_ledger_account_id", Long.class),
                record.get("party_id", Long.class),
                record.get("amount", BigDecimal.class),
                record.get("cheque_date", LocalDate.class),
                record.get("post_date", LocalDate.class),
                record.get("status", String.class),
                record.get("bill_no", String.class),
                record.get("resubmission_of_id", Long.class),
                record.get("cleared_at", OffsetDateTime.class),
                record.get("clear_narration", String.class),
                record.get("journal_entry_id", Long.class),
                record.get("version", Long.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class));
    }

    private static ChequeRow mapRow(Record record) {
        return new ChequeRow(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("direction", String.class),
                record.get("cheque_no", String.class),
                record.get("bank_account_id", Long.class),
                record.get("bank_account_name", String.class),
                record.get("counter_ledger_account_id", Long.class),
                record.get("counter_ledger_name", String.class),
                record.get("party_id", Long.class),
                record.get("party_name", String.class),
                record.get("amount", BigDecimal.class),
                record.get("cheque_date", LocalDate.class),
                record.get("post_date", LocalDate.class),
                record.get("status", String.class),
                record.get("bill_no", String.class),
                record.get("resubmission_of_id", Long.class),
                record.get("cleared_at", OffsetDateTime.class),
                record.get("clear_narration", String.class),
                record.get("journal_entry_id", Long.class),
                record.get("version", Long.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class));
    }
}
