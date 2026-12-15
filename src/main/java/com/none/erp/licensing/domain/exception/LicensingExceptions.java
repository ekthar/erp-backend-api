package com.none.erp.licensing.domain.exception;

public final class LicensingExceptions {
    private LicensingExceptions() {}

    public static class NotFound extends RuntimeException {
        public NotFound(String message) { super(message); }
    }

    public static class Conflict extends RuntimeException {
        public Conflict(String message) { super(message); }
    }

    /** Cryptographically invalid, malformed, expired or hardware-mismatched license. */
    public static class InvalidLicense extends RuntimeException {
        public InvalidLicense(String message) { super(message); }
    }

    /** A plan quota or module gate blocks the operation. */
    public static class QuotaExceeded extends RuntimeException {
        public QuotaExceeded(String message) { super(message); }
    }

    /**
     * The organization's subscription state (expired trial, lapsed subscription beyond
     * grace, cancelled, or a deactivated tenant) does not allow new billable
     * transactions. Mapped to HTTP 409 by the shared GlobalExceptionHandler.
     */
    public static class SubscriptionExpired extends RuntimeException {
        public SubscriptionExpired(String message) { super(message); }
    }
}
