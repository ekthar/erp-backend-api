package com.none.erp.accounting.application.service;

import com.none.erp.sale.event.SaleCompletedEvent;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

/**
 * Owns the accounting-side ledger posting for completed sales.
 *
 * <p>This logic previously lived in {@code com.none.erp.sale.application.service.SaleAccountingPostingService},
 * which was a module-boundary violation (the sale module wrote accounting-owned tables). It now lives in and
 * is owned by the accounting module and uses accounting's own {@link DSLContext} access.</p>
 *
 * <p>The posting runs in its own transaction ({@link Propagation#REQUIRES_NEW}) because it is invoked from a
 * {@code @TransactionalEventListener(AFTER_COMMIT)} handler, which fires after the publishing transaction has
 * already committed.</p>
 */
@Service
public class SaleLedgerPostingService {

    private final DSLContext dsl;

    public SaleLedgerPostingService(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void post(SaleCompletedEvent sale) {
        Record mapping = dsl.select().from(table("sales_ledger_mappings"))
                .where(field("organization_id", Long.class).eq(sale.organizationId())).fetchOne();
        if (mapping == null) return;
        if (dsl.fetchExists(selectOne().from(table("journal_entries"))
                .where(field("organization_id", Long.class).eq(sale.organizationId()))
                .and(field("source_type", String.class).eq("SALE"))
                .and(field("source_id", Long.class).eq(sale.saleId())))) return;

        Long revenue = activeAccount(mapping.get("revenue_account_id", Long.class), sale.organizationId(), "Revenue");
        Long tax = mapping.get("output_cgst_account_id", Long.class);
        BigDecimal taxAmount = money(sale.taxAmount());
        if (taxAmount.signum() > 0) tax = activeAccount(tax, sale.organizationId(), "Output tax");
        Long receivable = mapping.get("receivable_account_id", Long.class);
        if (receivable == null) throw new IllegalStateException("Receivable account mapping is required for sale posting");
        receivable = activeAccount(receivable, sale.organizationId(), "Receivable");

        Record header = dsl.insertInto(table("journal_entries"))
                .set(field("organization_id", Long.class), sale.organizationId())
                .set(field("store_id", Long.class), sale.storeId())
                .set(field("entry_no", String.class), "SALE-" + sale.saleId())
                .set(field("entry_date"), sale.businessDate())
                .set(field("source_type", String.class), "SALE")
                .set(field("source_id", Long.class), sale.saleId())
                .set(field("narration", String.class), "Sale " + sale.saleNo())
                .set(field("status", String.class), "POSTED")
                .set(field("posted_at", OffsetDateTime.class), OffsetDateTime.now())
                .returning(field("id", Long.class)).fetchOne();
        if (header == null) throw new IllegalStateException("Sale journal entry was not created");
        Long entryId = header.get(field("id", Long.class));
        BigDecimal revenueAmount = money(sale.grandTotal()).subtract(taxAmount).setScale(2, RoundingMode.HALF_UP);
        line(entryId, revenue, BigDecimal.ZERO, revenueAmount, sale.saleId());
        if (taxAmount.signum() > 0) line(entryId, tax, BigDecimal.ZERO, taxAmount, sale.saleId());
        Long receivableLine = line(entryId, receivable, money(sale.grandTotal()), BigDecimal.ZERO, sale.saleId());
        if (sale.customerId() != null) {
            dsl.insertInto(table("accounts_receivable"))
                    .set(field("customer_id", Long.class), sale.customerId())
                    .set(field("journal_entry_line_id", Long.class), receivableLine)
                    .set(field("document_type", String.class), "SALE_INVOICE")
                    .set(field("document_id", Long.class), sale.saleId())
                    .set(field("debit", BigDecimal.class), money(sale.grandTotal()))
                    .set(field("credit", BigDecimal.class), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                    .set(field("balance", BigDecimal.class), money(sale.grandTotal()))
                    .set(field("due_date"), sale.businessDate()).execute();
        }
    }

    private Long activeAccount(Long accountId, Long organizationId, String label) {
        if (accountId == null || !dsl.fetchExists(selectOne().from(table("accounts"))
                .where(field("id", Long.class).eq(accountId)).and(field("organization_id", Long.class).eq(organizationId))
                .and(field("is_active", Boolean.class).eq(true)))) {
            throw new IllegalStateException(label + " account mapping is invalid");
        }
        return accountId;
    }

    private Long line(Long entryId, Long accountId, BigDecimal debit, BigDecimal credit, Long saleId) {
        Record row = dsl.insertInto(table("journal_entry_lines"))
                .set(field("journal_entry_id", Long.class), entryId).set(field("account_id", Long.class), accountId)
                .set(field("debit", BigDecimal.class), money(debit)).set(field("credit", BigDecimal.class), money(credit))
                .set(field("reference_no", String.class), "SALE:" + saleId).returning(field("id", Long.class)).fetchOne();
        if (row == null) throw new IllegalStateException("Sale journal line was not created");
        return row.get(field("id", Long.class));
    }

    private BigDecimal money(BigDecimal value) { return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP); }
}
