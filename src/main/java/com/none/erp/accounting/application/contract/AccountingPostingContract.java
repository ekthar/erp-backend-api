package com.none.erp.accounting.application.contract;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Contract exposed by the accounting module for posting purchasing-originated ledger entries.
 * Callers in other modules depend on this interface instead of reaching into accounting tables,
 * keeping the journal/accounts-payable writes inside the owning module.
 */
public interface AccountingPostingContract {

    void postPurchaseInvoice(PurchaseInvoicePosting posting);

    void postPurchaseReturnReversal(PurchaseReturnPosting posting);

    /** Payload for a purchase-invoice ledger posting. Mirrors the prior primitive argument list. */
    record PurchaseInvoicePosting(
            Long organizationId,
            Long storeId,
            Long supplierId,
            Long invoiceId,
            BigDecimal subtotal,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal cess,
            BigDecimal total,
            LocalDate invoiceDate) {
    }

    /** Payload for a purchase-return reversal ledger posting. Mirrors the prior argument list. */
    record PurchaseReturnPosting(
            Long organizationId,
            Long storeId,
            Long supplierId,
            Long returnId,
            BigDecimal subtotal,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal cess,
            BigDecimal total,
            LocalDate returnDate) {
    }
}
