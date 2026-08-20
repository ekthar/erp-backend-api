package com.ruledbooks.erp.adjustment.domain.exception;

public final class StockAdjustmentExceptions {

    private StockAdjustmentExceptions() {
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Stock adjustment not found with ID: " + id);
        }
    }

    public static class WarehouseNotFound extends RuntimeException {
        public WarehouseNotFound(Long id) {
            super("Warehouse not found in this organization with ID: " + id);
        }
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String adjustmentNo) {
            super("Stock adjustment number already exists for this store: " + adjustmentNo);
        }
    }

    public static class InvalidState extends RuntimeException {
        public InvalidState(Long id, String status) {
            super("Stock adjustment " + id + " cannot be changed from status " + status);
        }
    }

    public static class EmptyVariance extends RuntimeException {
        public EmptyVariance(Long id) {
            super("Stock adjustment " + id + " has no variance to approve");
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Stock adjustment was modified by another request; reload it and try again (id: " + id + ")");
        }
    }

    public static class ProductNotFound extends RuntimeException {
        public ProductNotFound(Long id) {
            super("Product not found in this organization with ID: " + id);
        }
    }

    public static class ProductUnitNotFound extends RuntimeException {
        public ProductUnitNotFound(Long id) {
            super("Product unit does not belong to the selected product: " + id);
        }
    }

    public static class ProductBatchNotFound extends RuntimeException {
        public ProductBatchNotFound(Long id) {
            super("Product batch does not belong to the selected product: " + id);
        }
    }
}
