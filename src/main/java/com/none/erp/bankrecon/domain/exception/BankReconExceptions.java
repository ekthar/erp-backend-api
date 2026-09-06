package com.none.erp.bankrecon.domain.exception;

public final class BankReconExceptions {
    private BankReconExceptions() {}

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Bank reconciliation entity not found: " + id);
        }

        public NotFound(String message) {
            super(message);
        }
    }

    /** Optimistic-lock mismatch on a concurrent statement/line edit. */
    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Bank reconciliation entity was modified concurrently, expected version no longer current: " + id);
        }
    }

    /** An illegal lifecycle transition (e.g. deleting a RECONCILED statement). */
    public static class InvalidState extends RuntimeException {
        public InvalidState(String message) {
            super(message);
        }
    }
}
