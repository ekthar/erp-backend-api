package com.none.erp.outbox.domain.exception;

public final class OutboxExceptions {

    private OutboxExceptions() {
    }

    /**
     * Raised when a dead-lettered outbox event cannot be located for the current tenant,
     * either because the id is unknown, belongs to another organization, or the event is
     * no longer in the {@code DEAD_LETTER} state (the tenant-scoped update affects zero rows).
     */
    public static class DeadLetterNotFound extends RuntimeException {
        public DeadLetterNotFound(Long id) {
            super("No dead-lettered outbox event found for id " + id);
        }
    }
}
