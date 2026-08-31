package com.none.erp.accounting.application.service;

import com.none.erp.purchasing.application.contract.AccountingPostingContract;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.jooq.impl.DSL.*;

/**
 * Accounting-owned implementation of {@link AccountingPostingContract}. Posts purchase invoices
 * and purchase-return reversals into the journal/accounts-payable ledgers.
 *
 * <p>The {@code purchase_ledger_mappings} lookup is a purchasing-owned configuration table, but it
 * drives accounting account resolution; the read stays here (documented in the boundary allowlist)
 * so the posting behaviour is identical to the prior purchasing-side implementation.
 */
@Service
public class PurchaseLedgerPostingService implements AccountingPostingContract {

    private static final Table<Record> M = table("purchase_ledger_mappings");
    private final DSLContext dsl;

    public PurchaseLedgerPostingService(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    @Transactional
    public void postPurchaseInvoice(PurchaseInvoicePosting posting) {
        Long organizationId = posting.organizationId();
        Long storeId = posting.storeId();
        Long supplierId = posting.supplierId();
        Long invoiceId = posting.invoiceId();
        BigDecimal subtotal = posting.subtotal();
        BigDecimal cgst = posting.cgst();
        BigDecimal sgst = posting.sgst();
        BigDecimal igst = posting.igst();
        BigDecimal cess = posting.cess();
        BigDecimal total = posting.total();
        LocalDate invoiceDate = posting.invoiceDate();

        BigDecimal payable = total.setScale(2, RoundingMode.HALF_UP);
        BigDecimal debits = subtotal.add(cgst).add(sgst).add(igst).add(cess).setScale(2, RoundingMode.HALF_UP);
        if (debits.compareTo(payable) != 0) {
            throw new IllegalArgumentException("Purchase invoice tax components do not reconcile with the payable total");
        }

        Record mapping = dsl.select().from(M)
                .where(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional()
                .orElseThrow(() -> new IllegalStateException("Purchase ledger mapping is not configured for organization " + organizationId));

        Long inventoryAccount = validateMappedAccount(mapping, organizationId, "inventory_account_id", "Inventory");
        Long cgstAccount = validateMappedAccount(mapping, organizationId, "input_cgst_account_id", "Input CGST");
        Long sgstAccount = validateMappedAccount(mapping, organizationId, "input_sgst_account_id", "Input SGST");
        Long igstAccount = validateMappedAccount(mapping, organizationId, "input_igst_account_id", "Input IGST");
        Long payableAccount = validateMappedAccount(mapping, organizationId, "payable_account_id", "Supplier payable");
        Long cessAccount = cess.signum() > 0
                ? validateMappedAccount(mapping, organizationId, "input_cess_account_id", "Input cess")
                : nullableMappedAccount(mapping, organizationId, "input_cess_account_id", "Input cess");

        Record entry = dsl.insertInto(table("journal_entries"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("entry_no", String.class), "PURCHASE-" + invoiceId + "-" + UUID.randomUUID())
                .set(field("entry_date", LocalDate.class), invoiceDate)
                .set(field("source_type", String.class), "PURCHASE_INVOICE")
                .set(field("source_id", Long.class), invoiceId)
                .set(field("narration", String.class), "Purchase invoice " + invoiceId)
                .set(field("status", String.class), "POSTED")
                .set(field("posted_at", OffsetDateTime.class), OffsetDateTime.now())
                .returning(field("id", Long.class))
                .fetchOne();
        if (entry == null) {
            throw new IllegalStateException("Purchase journal entry was not created");
        }
        Long entryId = entry.get(field("id", Long.class));

        insertLine(entryId, inventoryAccount, subtotal, BigDecimal.ZERO, invoiceId, null);
        insertLine(entryId, cgstAccount, cgst, BigDecimal.ZERO, invoiceId, null);
        insertLine(entryId, sgstAccount, sgst, BigDecimal.ZERO, invoiceId, null);
        insertLine(entryId, igstAccount, igst, BigDecimal.ZERO, invoiceId, null);
        insertLine(entryId, cessAccount, cess, BigDecimal.ZERO, invoiceId, null);
        Long payableLine = insertLine(entryId, payableAccount, BigDecimal.ZERO, payable, invoiceId, supplierId);

        dsl.insertInto(table("accounts_payable"))
                .set(field("supplier_id", Long.class), supplierId)
                .set(field("journal_entry_line_id", Long.class), payableLine)
                .set(field("document_type", String.class), "PURCHASE_INVOICE")
                .set(field("document_id", Long.class), invoiceId)
                .set(field("debit", BigDecimal.class), BigDecimal.ZERO)
                .set(field("credit", BigDecimal.class), payable)
                .set(field("balance", BigDecimal.class), payable)
                .set(field("due_date", LocalDate.class), invoiceDate)
                .execute();
    }

    @Override
    @Transactional
    public void postPurchaseReturnReversal(PurchaseReturnPosting posting) {
        Long organizationId = posting.organizationId();
        Long storeId = posting.storeId();
        Long supplierId = posting.supplierId();
        Long returnId = posting.returnId();
        BigDecimal subtotal = posting.subtotal();
        BigDecimal cgst = posting.cgst();
        BigDecimal sgst = posting.sgst();
        BigDecimal igst = posting.igst();
        BigDecimal cess = posting.cess();
        BigDecimal total = posting.total();
        LocalDate returnDate = posting.returnDate();

        BigDecimal inventoryValue = subtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal payableValue = total.setScale(2, RoundingMode.HALF_UP);
        BigDecimal debits = payableValue;
        BigDecimal credits = inventoryValue.add(cgst).add(sgst).add(igst).add(cess).setScale(2, RoundingMode.HALF_UP);
        if (payableValue.signum() <= 0 || debits.compareTo(credits) != 0) throw new IllegalArgumentException("Purchase return amounts do not reconcile");
        Record mapping = dsl.select().from(M).where(field("organization_id", Long.class).eq(organizationId)).fetchOptional()
                .orElseThrow(() -> new IllegalStateException("Purchase ledger mapping is not configured for organization " + organizationId));
        Long inventoryAccount = validateMappedAccount(mapping, organizationId, "inventory_account_id", "Inventory");
        Long cgstAccount = validateMappedAccount(mapping, organizationId, "input_cgst_account_id", "Input CGST");
        Long sgstAccount = validateMappedAccount(mapping, organizationId, "input_sgst_account_id", "Input SGST");
        Long igstAccount = validateMappedAccount(mapping, organizationId, "input_igst_account_id", "Input IGST");
        Long payableAccount = validateMappedAccount(mapping, organizationId, "payable_account_id", "Supplier payable");
        Long cessAccount = cess.signum() > 0 ? validateMappedAccount(mapping, organizationId, "input_cess_account_id", "Input cess") : nullableMappedAccount(mapping, organizationId, "input_cess_account_id", "Input cess");
        Record entry = dsl.insertInto(table("journal_entries"))
                .set(field("organization_id", Long.class), organizationId).set(field("store_id", Long.class), storeId)
                .set(field("entry_no", String.class), "PURCHASE-RETURN-" + returnId + "-" + UUID.randomUUID())
                .set(field("entry_date", LocalDate.class), returnDate).set(field("source_type", String.class), "PURCHASE_RETURN")
                .set(field("source_id", Long.class), returnId).set(field("narration", String.class), "Purchase return " + returnId)
                .set(field("status", String.class), "POSTED").set(field("posted_at", OffsetDateTime.class), OffsetDateTime.now())
                .returning(field("id", Long.class)).fetchOne();
        if (entry == null) throw new IllegalStateException("Purchase return journal entry was not created");
        Long entryId = entry.get(field("id", Long.class));
        Long payableLine = insertLine(entryId, payableAccount, payableValue, BigDecimal.ZERO, returnId, supplierId);
        insertLine(entryId, inventoryAccount, BigDecimal.ZERO, inventoryValue, returnId, null);
        insertLine(entryId, cgstAccount, BigDecimal.ZERO, cgst, returnId, null);
        insertLine(entryId, sgstAccount, BigDecimal.ZERO, sgst, returnId, null);
        insertLine(entryId, igstAccount, BigDecimal.ZERO, igst, returnId, null);
        insertLine(entryId, cessAccount, BigDecimal.ZERO, cess, returnId, null);
        dsl.insertInto(table("accounts_payable")).set(field("supplier_id", Long.class), supplierId).set(field("journal_entry_line_id", Long.class), payableLine)
                .set(field("document_type", String.class), "PURCHASE_RETURN").set(field("document_id", Long.class), returnId)
                .set(field("debit", BigDecimal.class), payableValue).set(field("credit", BigDecimal.class), BigDecimal.ZERO)
                .set(field("balance", BigDecimal.class), payableValue.negate()).set(field("due_date", LocalDate.class), returnDate).execute();
    }

    private Long validateMappedAccount(Record mapping, Long organizationId, String column, String label) {
        Long accountId = mapping.get(field(column, Long.class));
        if (accountId == null) {
            throw new IllegalStateException(label + " account mapping is missing for organization " + organizationId);
        }
        if (!accountIsActiveForOrganization(accountId, organizationId)) {
            throw new IllegalStateException(label + " account mapping is not an active account in organization " + organizationId);
        }
        return accountId;
    }

    private Long nullableMappedAccount(Record mapping, Long organizationId, String column, String label) {
        Long accountId = mapping.get(field(column, Long.class));
        if (accountId != null && !accountIsActiveForOrganization(accountId, organizationId)) {
            throw new IllegalStateException(label + " account mapping is not an active account in organization " + organizationId);
        }
        return accountId;
    }

    private boolean accountIsActiveForOrganization(Long accountId, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("accounts"))
                .where(field("id", Long.class).eq(accountId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("is_active", Boolean.class).eq(true)));
    }

    private Long insertLine(Long entryId, Long accountId, BigDecimal debit, BigDecimal credit,
                            Long invoiceId, Long partyId) {
        if (debit.signum() == 0 && credit.signum() == 0) {
            return null;
        }
        Record line = dsl.insertInto(table("journal_entry_lines"))
                .set(field("journal_entry_id", Long.class), entryId)
                .set(field("account_id", Long.class), accountId)
                .set(field("debit", BigDecimal.class), debit.setScale(2, RoundingMode.HALF_UP))
                .set(field("credit", BigDecimal.class), credit.setScale(2, RoundingMode.HALF_UP))
                .set(field("party_id", Long.class), partyId)
                .set(field("reference_no", String.class), "PURCHASE_INVOICE:" + invoiceId)
                .returning(field("id", Long.class))
                .fetchOne();
        if (line == null) {
            throw new IllegalStateException("Purchase journal line was not created");
        }
        return line.get(field("id", Long.class));
    }
}
