package com.ruledbooks.erp.location.domain.exception;

public final class WarehouseLocationExceptions {

    private WarehouseLocationExceptions() {
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String code) {
            super("Warehouse location code already exists in this warehouse: " + code);
        }
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Warehouse location not found with ID: " + id);
        }
    }

    public static class WarehouseNotFound extends RuntimeException {
        public WarehouseNotFound(Long id) {
            super("Warehouse not found in this organization with ID: " + id);
        }
    }

    public static class ParentNotFound extends RuntimeException {
        public ParentNotFound(Long id) {
            super("Parent location not found in the selected warehouse with ID: " + id);
        }
    }

    public static class Cycle extends RuntimeException {
        public Cycle(Long id) {
            super("A location cannot be its own ancestor (location ID: " + id + ")");
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Warehouse location was modified by another request; reload it and try again (id: " + id + ")");
        }
    }
}
