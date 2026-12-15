package com.none.erp.accounting.voucher.domain.exception;

/**
 * Typed exceptions for the voucher module, mapped to HTTP status codes by
 * {@code VoucherExceptionHandler}: {@link InvalidVoucher} -> 400,
 * {@link NotFound} -> 404, {@link StatusConflict} / {@link VersionConflict} -> 409.
 */
public final class VoucherExceptions {
    private VoucherExceptions() { }

    /** Client input violates a voucher type rule or names an unknown type. */
    public static class InvalidVoucher extends RuntimeException {
        public InvalidVoucher(String message) { super(message); }
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) { super("Voucher not found with ID: " + id); }
    }

    /** Raised when voiding a voucher that is not in the POSTED state. */
    public static class StatusConflict extends RuntimeException {
        public StatusConflict(String message) { super(message); }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Voucher was modified by another request; reload it and try again (id: " + id + ")");
        }
    }
}
