package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.repository.PurchasePostingRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPurchasePostingRepository implements PurchasePostingRepository {

    private final DSLContext dsl;

    public JooqPurchasePostingRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<PurchaseLedgerMapping> findLedgerMapping(Long organizationId) {
        Record mapping = dsl.select().from(table("purchase_ledger_mappings"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .fetchOne();
        return Optional.ofNullable(mapping)
                .map(row -> new PurchaseLedgerMapping(
                        row.get("inventory_account_id", Long.class),
                        row.get("input_cgst_account_id", Long.class),
                        row.get("input_sgst_account_id", Long.class),
                        row.get("input_igst_account_id", Long.class),
                        row.get("input_cess_account_id", Long.class),
                        row.get("payable_account_id", Long.class)));
    }

    @Override
    public boolean accountIsActive(Long accountId, Long organizationId) {
        return accountId != null && dsl.fetchExists(selectOne().from(table("accounts"))
                .where(field("id", Long.class).eq(accountId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("is_active", Boolean.class).eq(true)));
    }

    @Override
    public long insertJournalEntry(PurchaseJournalHeader header) {
        Record row = dsl.insertInto(table("journal_entries"))
                .set(field("organization_id", Long.class), header.organizationId())
                .set(field("store_id", Long.class), header.storeId())
                .set(field("entry_no", String.class), header.entryNo())
                .set(field("entry_date", LocalDate.class), header.entryDate())
                .set(field("source_type", String.class), header.sourceType())
                .set(field("source_id", Long.class), header.sourceId())
                .set(field("narration", String.class), header.narration())
                .set(field("status", String.class), header.status())
                .set(field("posted_at", OffsetDateTime.class), header.postedAt())
                .returning(field("id", Long.class))
                .fetchOne();
        if (row == null) {
            throw new IllegalStateException("PURCHASE_RETURN".equals(header.sourceType())
                    ? "Purchase return journal entry was not created"
                    : "Purchase journal entry was not created");
        }
        return row.get(field("id", Long.class));
    }

    @Override
    public long insertJournalLine(long entryId, long accountId, BigDecimal debit, BigDecimal credit,
                                  Long partyId, String referenceNo) {
        Record row = dsl.insertInto(table("journal_entry_lines"))
                .set(field("journal_entry_id", Long.class), entryId)
                .set(field("account_id", Long.class), accountId)
                .set(field("debit", BigDecimal.class), debit.setScale(2, RoundingMode.HALF_UP))
                .set(field("credit", BigDecimal.class), credit.setScale(2, RoundingMode.HALF_UP))
                .set(field("party_id", Long.class), partyId)
                .set(field("reference_no", String.class), referenceNo)
                .returning(field("id", Long.class))
                .fetchOne();
        if (row == null) {
            throw new IllegalStateException("Purchase journal line was not created");
        }
        return row.get(field("id", Long.class));
    }

    @Override
    public void insertPayable(SubLedgerMovement movement) {
        dsl.insertInto(table("accounts_payable"))
                .set(field("organization_id", Long.class), movement.organizationId())
                .set(field("supplier_id", Long.class), movement.supplierId())
                .set(field("journal_entry_line_id", Long.class), movement.journalEntryLineId())
                .set(field("document_type", String.class), movement.documentType())
                .set(field("document_id", Long.class), movement.documentId())
                .set(field("debit", BigDecimal.class), movement.debit())
                .set(field("credit", BigDecimal.class), movement.credit())
                .set(field("balance", BigDecimal.class), movement.balance())
                .set(field("due_date", LocalDate.class), movement.dueDate())
                .execute();
    }
}
