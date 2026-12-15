package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.repository.SalePostingRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSalePostingRepository implements SalePostingRepository {

    private final DSLContext dsl;

    public JooqSalePostingRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<SaleLedgerMapping> findLedgerMapping(Long organizationId) {
        Record mapping = dsl.select().from(table("sales_ledger_mappings"))
                .where(field("organization_id", Long.class).eq(organizationId)).fetchOne();
        return Optional.ofNullable(mapping)
                .map(row -> new SaleLedgerMapping(
                        row.get("revenue_account_id", Long.class),
                        row.get("output_cgst_account_id", Long.class),
                        row.get("receivable_account_id", Long.class)));
    }

    @Override
    public boolean existsPostedEntryForSale(Long organizationId, Long saleId) {
        return dsl.fetchExists(selectOne().from(table("journal_entries"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("source_type", String.class).eq("SALE"))
                .and(field("source_id", Long.class).eq(saleId)));
    }

    @Override
    public boolean accountIsActive(Long accountId, Long organizationId) {
        return accountId != null && dsl.fetchExists(selectOne().from(table("accounts"))
                .where(field("id", Long.class).eq(accountId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("is_active", Boolean.class).eq(true)));
    }

    @Override
    public long insertJournalEntry(SaleJournalHeader header) {
        Record row = dsl.insertInto(table("journal_entries"))
                .set(field("organization_id", Long.class), header.organizationId())
                .set(field("store_id", Long.class), header.storeId())
                .set(field("entry_no", String.class), header.entryNo())
                .set(field("entry_date"), header.entryDate())
                .set(field("source_type", String.class), header.sourceType())
                .set(field("source_id", Long.class), header.sourceId())
                .set(field("narration", String.class), header.narration())
                .set(field("status", String.class), header.status())
                .set(field("posted_at", OffsetDateTime.class), header.postedAt())
                .returning(field("id", Long.class)).fetchOne();
        if (row == null) {
            throw new IllegalStateException("Sale journal entry was not created");
        }
        return row.get(field("id", Long.class));
    }

    @Override
    public long insertJournalLine(long entryId, long accountId, BigDecimal debit, BigDecimal credit, String referenceNo) {
        Record row = dsl.insertInto(table("journal_entry_lines"))
                .set(field("journal_entry_id", Long.class), entryId)
                .set(field("account_id", Long.class), accountId)
                .set(field("debit", BigDecimal.class), JooqAccountingSupport.money(debit))
                .set(field("credit", BigDecimal.class), JooqAccountingSupport.money(credit))
                .set(field("reference_no", String.class), referenceNo)
                .returning(field("id", Long.class)).fetchOne();
        if (row == null) {
            throw new IllegalStateException("Sale journal line was not created");
        }
        return row.get(field("id", Long.class));
    }

    @Override
    public void insertReceivable(SubLedgerMovement movement) {
        dsl.insertInto(table("accounts_receivable"))
                .set(field("organization_id", Long.class), movement.organizationId())
                .set(field("customer_id", Long.class), movement.customerId())
                .set(field("journal_entry_line_id", Long.class), movement.journalEntryLineId())
                .set(field("document_type", String.class), movement.documentType())
                .set(field("document_id", Long.class), movement.documentId())
                .set(field("debit", BigDecimal.class), JooqAccountingSupport.money(movement.debit()))
                .set(field("credit", BigDecimal.class), JooqAccountingSupport.money(movement.credit()))
                .set(field("balance", BigDecimal.class), JooqAccountingSupport.money(movement.balance()))
                .set(field("due_date"), movement.dueDate()).execute();
    }
}
