package com.none.erp.accounting.voucher.domain.model;

/**
 * Voucher types and their document-numbering prefixes. The prefix is combined with
 * the voucher year and a per-(organization, type) counter by
 * {@code VoucherNumberGenerator}, e.g. {@code CP-2026/00042}.
 */
public enum VoucherType {
    CASH_PAYMENT("CP"),
    BANK_PAYMENT("BP"),
    CASH_RECEIPT("CR"),
    BANK_RECEIPT("BR"),
    JOURNAL("JV"),
    MULTI_JOURNAL("MJ"),
    DEBIT_NOTE("DN"),
    CREDIT_NOTE("CN"),
    CONTRA("CT"),
    OPENING_BALANCE("OB");

    private final String prefix;

    VoucherType(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }

    /** True for the voucher types that move money through a cash/bank ledger account. */
    public boolean cashBankBacked() {
        return this == CASH_PAYMENT || this == BANK_PAYMENT
                || this == CASH_RECEIPT || this == BANK_RECEIPT || this == CONTRA;
    }

    /** True for BANK_PAYMENT / BANK_RECEIPT, the only types that accept a cheque number. */
    public boolean bankType() {
        return this == BANK_PAYMENT || this == BANK_RECEIPT;
    }

    /** Parses the wire representation, throwing the typed 400 error for unknown values. */
    public static VoucherType parse(String raw) {
        if (raw != null) {
            try {
                return valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // fall through to the typed error
            }
        }
        throw new com.none.erp.accounting.voucher.domain.exception.VoucherExceptions.InvalidVoucher(
                "Unknown voucher type: " + raw);
    }
}
