package com.none.erp.tax.gstr.domain.exception;

public final class GstrExceptions {
    private GstrExceptions() {}

    /** Malformed or unrecognized GSTR-2B portal payload. */
    public static class ImportParseFailed extends RuntimeException {
        public ImportParseFailed(String message) { super(message); }
        public ImportParseFailed(String message, Throwable cause) { super(message, cause); }
    }

    /** GSTR-2B import / reconciliation requested for an unknown or out-of-tenant id. */
    public static class ImportNotFound extends RuntimeException {
        public ImportNotFound(Long importId) { super("GSTR-2B import not found: " + importId); }
    }

    /** A period that has already been reconciled cannot be silently re-imported. */
    public static class ImportAlreadyReconciled extends RuntimeException {
        public ImportAlreadyReconciled(int month, int year) {
            super("GSTR-2B for period " + month + "/" + year
                    + " has already been reconciled and cannot be re-imported");
        }
    }

    /** Bad request: invalid period, missing organization context, bad file, etc. */
    public static class ValidationFailed extends RuntimeException {
        public ValidationFailed(String message) { super(message); }
    }
}
