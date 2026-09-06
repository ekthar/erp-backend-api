package com.none.erp.organization.businessunit.domain.exception;

/**
 * Domain exceptions for the business unit feature. Mapped by
 * {@code BusinessUnitExceptionHandler}: NotFound -> 404,
 * VersionConflict / InvalidState (duplicate code, cycle/nesting violation,
 * guards) -> 409.
 */
public final class BusinessUnitExceptions {

    private BusinessUnitExceptions() {
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Business unit not found: " + id);
        }
    }

    /** Optimistic-lock mismatch on a concurrent business unit edit. */
    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Business unit was modified concurrently, expected version no longer current: " + id);
        }
    }

    /** Duplicate code, nesting/cycle violation, or a guarded deactivate/delete. */
    public static class InvalidState extends RuntimeException {
        public InvalidState(String message) {
            super(message);
        }
    }
}
