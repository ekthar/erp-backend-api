package com.none.erp.pdc.domain.exception;

public final class PdcExceptions {
    private PdcExceptions() {}

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("PDC cheque not found: " + id);
        }
    }

    /** Optimistic-lock mismatch on a concurrent cheque/limit edit. */
    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("PDC cheque was modified concurrently, expected version no longer current: " + id);
        }
    }

    /** An illegal lifecycle transition (e.g. clearing an already-cleared cheque). */
    public static class InvalidState extends RuntimeException {
        public InvalidState(String message) {
            super(message);
        }
    }

    /** Adding a PAYMENT cheque would exceed the per-day payment limit for its post date. */
    public static class LimitExceeded extends RuntimeException {
        public LimitExceeded(String message) {
            super(message);
        }
    }
}
