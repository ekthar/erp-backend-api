package com.none.erp.tax.gstr.domain.model;

/**
 * Reconciliation outcome of one GSTR-2B invoice against the books-side purchase invoices.
 * Stored in {@code gstr_2b_invoices.match_status} (mirrors the CHECK constraint in V564).
 */
public enum Gstr2bMatchStatus {
    PENDING,
    MATCHED,
    POSSIBLE_MATCH,
    MISMATCH,
    MISSING_IN_BOOKS
}
