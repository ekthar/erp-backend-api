package com.none.erp.eventsubscription.domain.exception;

public final class EventSubscriptionExceptions {
    private EventSubscriptionExceptions() {}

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
