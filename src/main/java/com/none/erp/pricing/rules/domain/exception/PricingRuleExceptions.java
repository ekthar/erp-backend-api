package com.none.erp.pricing.rules.domain.exception;

/**
 * Exceptions for the pricing rules subpackage. Mapped to HTTP status codes by
 * {@code com.none.erp.pricing.rules.presentation.rest.PricingRuleExceptionHandler}:
 * InvalidRule -> 400, NotFound -> 404, Conflict/VersionConflict -> 409.
 */
public final class PricingRuleExceptions {

    private PricingRuleExceptions() {
    }

    /** The condition or action JSON (or a plain field) failed validation. */
    public static class InvalidRule extends RuntimeException {
        public InvalidRule(String message) {
            super(message);
        }
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Pricing rule not found: " + id);
        }
    }

    public static class Conflict extends RuntimeException {
        public Conflict(String message) {
            super(message);
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Pricing rule was changed by another user: " + id);
        }
    }
}
