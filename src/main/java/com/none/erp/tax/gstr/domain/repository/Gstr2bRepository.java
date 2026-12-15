package com.none.erp.tax.gstr.domain.repository;

import com.none.erp.tax.gstr.domain.model.Gstr2bImport;
import com.none.erp.tax.gstr.domain.model.Gstr2bInvoice;
import com.none.erp.tax.gstr.domain.model.Gstr2bMatchStatus;

import java.util.List;
import java.util.Optional;

/** Persistence port for imported GSTR-2B payloads and their reconciliation state. */
public interface Gstr2bRepository {

    Gstr2bImport insertImport(Gstr2bImport gstrImport);

    void insertInvoices(Long importId, List<Gstr2bInvoice> invoices);

    /** Replaces an existing import for the same period: deletes the import row (invoices cascade). */
    void deleteImport(Long importId);

    Optional<Gstr2bImport> findImportById(Long organizationId, Long importId);

    Optional<Gstr2bImport> findImportByPeriod(Long organizationId, int periodMonth, int periodYear);

    /** Number of invoice rows whose match_status is anything other than PENDING. */
    long countReconciledInvoices(Long importId);

    List<Gstr2bInvoice> findInvoices(Long importId);

    /** Total invoice rows for the import, or only those in the given status when non-null. */
    long countInvoices(Long importId, Gstr2bMatchStatus status);

    /** Sum of IGST+CGST+SGST+cess over the invoice rows in the given statuses. */
    java.math.BigDecimal sumTaxByStatus(Long importId, List<Gstr2bMatchStatus> statuses);

    void updateMatchStatus(Long invoiceId, Gstr2bMatchStatus status, String matchNote);

    /** One paged slice of invoice rows ordered by gstin, invoice_no. */
    List<Gstr2bInvoice> pageInvoices(Long importId, int page, int size);
}
