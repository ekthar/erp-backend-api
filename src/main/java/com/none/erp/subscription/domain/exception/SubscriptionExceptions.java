package com.none.erp.subscription.domain.exception;

public final class SubscriptionExceptions {
    private SubscriptionExceptions() {}

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) { super("Subscription not found: " + id); }
    }
    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String message) { super(message); }
    }
    public static class Conflict extends RuntimeException {
        public Conflict(String message) { super(message); }
    }
}
