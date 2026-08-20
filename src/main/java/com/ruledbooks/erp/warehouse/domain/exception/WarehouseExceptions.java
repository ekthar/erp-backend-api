package com.ruledbooks.erp.warehouse.domain.exception;

public final class WarehouseExceptions {

    private WarehouseExceptions() {
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String code) {
            super("Warehouse code already exists for this store: " + code);
        }
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Warehouse not found with ID: " + id);
        }
    }

    public static class StoreNotFound extends RuntimeException {
        public StoreNotFound(Long id) {
            super("Store not found in this organization with ID: " + id);
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Warehouse was modified by another request; reload it and try again (id: " + id + ")");
        }
    }
}
