package com.none.erp.accounting.domain.exception;

/**
 * Typed exceptions for the accounting module. Mapped to HTTP status codes by
 * {@code AccountingExceptionHandler}; the {@code IllegalStatusTransition} carries the
 * offending transition for observability.
 */
public final class AccountingExceptions {
    private AccountingExceptions() { }

    public static class NotFound extends RuntimeException {
        public NotFound(String entity, Long id) { super(entity + " not found with ID: " + id); }
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String code) { super("Accounting code already exists in this organization: " + code); }
    }

    /** Raised when a master (group, account, cost center) is still referenced and cannot be deleted. */
    public static class InUse extends RuntimeException {
        public InUse(String message) { super(message); }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(String entity, Long id) {
            super(entity + " was modified by another request; reload it and try again (id: " + id + ")");
        }
    }

    public static class InvalidParent extends RuntimeException {
        public InvalidParent(Long id) { super("Account group parent does not belong to this organization: " + id); }
    }

    public static class SelfParent extends RuntimeException {
        public SelfParent() { super("An account group cannot be its own parent"); }
    }

    public static class Cycle extends RuntimeException {
        public Cycle() { super("An account group cannot be a parent of its own ancestor"); }
    }

    public static class InactiveAccount extends RuntimeException {
        public InactiveAccount(Long id) { super("Journal line account is not active in this organization: " + id); }
    }

    public static class UnbalancedEntry extends RuntimeException {
        public UnbalancedEntry(String detail) { super(detail); }
    }

    public static class PostingRuleMissing extends RuntimeException {
        public PostingRuleMissing(String sourceType, String ruleKey) {
            super("No active posting rule configured for source '" + sourceType + "' and role '" + ruleKey + "'");
        }
    }

    public static class IllegalStatusTransition extends RuntimeException {
        public IllegalStatusTransition(String message) { super(message); }
    }
}
