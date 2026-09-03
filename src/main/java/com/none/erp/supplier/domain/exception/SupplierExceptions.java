package com.none.erp.supplier.domain.exception;

public final class SupplierExceptions {
    private SupplierExceptions() {}

    public static class NotFound extends RuntimeException {
        public NotFound(String type, Long id) { super(type + " not found: " + id); }
    }
    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String message) { super(message); }
    }
    public static class Conflict extends RuntimeException {
        public Conflict(String message) { super(message); }
    }
    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) { super("Record was changed by another user: " + id); }
    }
}
