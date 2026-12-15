package com.none.erp.accounting.contract;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Port for purchase-originated ledger postings, owned by the accounting module and implemented
 * by its {@code PurchaseLedgerPostingService} (PR issue #73). Callers in the purchasing module
 * depend on this interface instead of reaching into accounting tables, keeping the
 * journal/accounts-payable writes inside the owning module.
 *
 * <p>Dependency note: accounting consumes purchasing's {@code PurchaseReceivedEvent}, so this
 * move introduces a purchasing -> accounting package edge; the module-cycle guard tolerates it
 * via the documented allowlist entry in {@code ModuleBoundaryArchTest}.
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
