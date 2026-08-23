package com.ruledbooks.erp.purchasing.application.service;

import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.jooq.impl.DSL.*;

@Service
public class PayablePostingService {
    private static final Table<Record> M = table("purchase_ledger_mappings");
    private final DSLContext dsl;
    public PayablePostingService(DSLContext dsl) { this.dsl = dsl; }

    @Transactional
    public void post(Long organizationId, Long supplierId, Long invoiceId, BigDecimal subtotal,
                     BigDecimal cgst, BigDecimal sgst, BigDecimal igst, BigDecimal cess, BigDecimal total,
                     LocalDate invoiceDate) {
        BigDecimal debits = subtotal.add(cgst).add(sgst).add(igst).add(cess).setScale(2, java.math.RoundingMode.HALF_UP);
        if (debits.compareTo(total.setScale(2, java.math.RoundingMode.HALF_UP)) != 0) throw new IllegalArgumentException("Purchase invoice tax components do not reconcile with the payable total");
        Record mapping = dsl.select().from(M).where(field("organization_id", Long.class).eq(organizationId)).fetchOptional().orElseThrow(() -> new IllegalStateException("Purchase ledger mapping is not configured for organization " + organizationId));
        Long entryId = dsl.insertInto(table("journal_entries")).set(field("organization_id",Long.class),organizationId).set(field("entry_no",String.class),"PURCHASE-"+invoiceId+"-"+UUID.randomUUID()).set(field("entry_date",LocalDate.class),invoiceDate).set(field("source_type",String.class),"PURCHASE_INVOICE").set(field("source_id",Long.class),invoiceId).set(field("narration",String.class),"Purchase invoice " + invoiceId).set(field("status",String.class),"POSTED").set(field("posted_at",OffsetDateTime.class),OffsetDateTime.now()).returning(field("id",Long.class)).fetchOne(field("id",Long.class));
        if (entryId == null) throw new IllegalStateException("Purchase journal entry was not created");
        insertLine(entryId, mapping.get(field("inventory_account_id",Long.class)), subtotal, BigDecimal.ZERO, invoiceId);
        insertLine(entryId, mapping.get(field("input_cgst_account_id",Long.class)), cgst, BigDecimal.ZERO, invoiceId);
        insertLine(entryId, mapping.get(field("input_sgst_account_id",Long.class)), sgst, BigDecimal.ZERO, invoiceId);
        insertLine(entryId, mapping.get(field("input_igst_account_id",Long.class)), igst, BigDecimal.ZERO, invoiceId);
        if (cess.signum() > 0 && mapping.get(field("input_cess_account_id",Long.class)) != null) insertLine(entryId, mapping.get(field("input_cess_account_id",Long.class)), cess, BigDecimal.ZERO, invoiceId);
        Long payableLine = insertLine(entryId, mapping.get(field("payable_account_id",Long.class)), BigDecimal.ZERO, total, invoiceId);
        dsl.insertInto(table("accounts_payable")).set(field("supplier_id",Long.class),supplierId).set(field("journal_entry_line_id",Long.class),payableLine).set(field("document_type",String.class),"PURCHASE_INVOICE").set(field("document_id",Long.class),invoiceId).set(field("debit",BigDecimal.class),BigDecimal.ZERO).set(field("credit",BigDecimal.class),total).set(field("balance",BigDecimal.class),total).set(field("due_date",LocalDate.class),invoiceDate).execute();
    }
    private Long insertLine(Long entryId, Long accountId, BigDecimal debit, BigDecimal credit, Long invoiceId) { if (debit.signum()==0 && credit.signum()==0) return null; Record r=dsl.insertInto(table("journal_entry_lines")).set(field("journal_entry_id",Long.class),entryId).set(field("account_id",Long.class),accountId).set(field("debit",BigDecimal.class),debit).set(field("credit",BigDecimal.class),credit).set(field("reference_no",String.class),"PURCHASE_INVOICE:"+invoiceId).returning(field("id",Long.class)).fetchOne(); if(r==null)throw new IllegalStateException("Purchase journal line was not created"); return r.get(field("id",Long.class)); }
}
