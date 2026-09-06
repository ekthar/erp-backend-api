package com.none.erp.bankrecon.infrastructure.persistence.jooq;

import com.none.erp.bankrecon.domain.repository.BankLedgerQueryRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * Reads the bank_recon_bank_journal_view (V562) — the module's only accounting
 * data surface. journal_entries / journal_entry_lines are never referenced from
 * Java directly; the view joins them SQL-side and this repository exposes
 * bank-ledger-signed candidates (debit - credit on the bank account line).
 */
@Repository
public class JooqBankLedgerQueryRepository implements BankLedgerQueryRepository {

    private static final Table<Record> VIEW = table("bank_recon_bank_journal_view");

    private final DSLContext dsl;

    public JooqBankLedgerQueryRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public List<JournalCandidate> findPostedBankCandidates(Long organizationId, Long bankAccountId,
                                                           LocalDate fromDate, LocalDate toDate) {
        return dsl.select()
                .from(VIEW)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("account_id", Long.class).eq(bankAccountId))
                .and(field("status", String.class).eq("POSTED"))
                .and(field("entry_date", LocalDate.class).ge(fromDate))
                .and(field("entry_date", LocalDate.class).le(toDate))
                .orderBy(field("entry_date", LocalDate.class).asc(), field("journal_line_id", Long.class).asc())
                .fetch(record -> new JournalCandidate(
                        record.get("journal_entry_id", Long.class),
                        record.get("journal_line_id", Long.class),
                        record.get("entry_no", String.class),
                        record.get("entry_date", LocalDate.class),
                        signedAmount(record),
                        record.get("reference_no", String.class),
                        record.get("source_type", String.class),
                        record.get("source_id", Long.class)));
    }

    @Override
    public Optional<BankLedgerEntry> findBankLedgerEntry(Long organizationId, Long journalEntryId,
                                                         Long bankAccountId) {
        List<Record> rows = dsl.select()
                .from(VIEW)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("journal_entry_id", Long.class).eq(journalEntryId))
                .fetch();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        boolean hasBankLine = false;
        BigDecimal signedAmount = BigDecimal.ZERO;
        for (Record record : rows) {
            if (bankAccountId.equals(record.get("account_id", Long.class))) {
                hasBankLine = true;
                signedAmount = signedAmount.add(signedAmount(record));
            }
        }
        Record first = rows.get(0);
        return Optional.of(new BankLedgerEntry(
                first.get("journal_entry_id", Long.class),
                first.get("entry_no", String.class),
                first.get("status", String.class),
                hasBankLine,
                signedAmount));
    }

    /** Bank ledger sign convention: debit - credit on the bank account line (money in = positive). */
    private BigDecimal signedAmount(Record record) {
        BigDecimal debit = record.get("debit", BigDecimal.class);
        BigDecimal credit = record.get("credit", BigDecimal.class);
        BigDecimal signed = (debit == null ? BigDecimal.ZERO : debit)
                .subtract(credit == null ? BigDecimal.ZERO : credit);
        return signed;
    }
}
