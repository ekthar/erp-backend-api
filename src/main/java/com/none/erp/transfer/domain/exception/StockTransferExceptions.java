package com.none.erp.transfer.domain.exception;

public final class StockTransferExceptions {

    private StockTransferExceptions() {
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Stock transfer not found with ID: " + id);
        }
    }

    public static class WarehouseNotFound extends RuntimeException {
        public WarehouseNotFound(Long id) {
            super("Warehouse not found in this organization with ID: " + id);
        }
    }

    public static class DifferentStores extends RuntimeException {
        public DifferentStores() {
            super("Both transfer warehouses must belong to the same store");
        }
    }

    public static class DestinationStoreMismatch extends RuntimeException {
        public DestinationStoreMismatch(Long warehouseId, Long storeId) {
            super("Destination warehouse " + warehouseId
                    + " does not belong to the destination branch (store) " + storeId);
        }
    }

    public static class BranchTransferSameStore extends RuntimeException {
        public BranchTransferSameStore() {
            super("Destination branch equals the source branch; omit toStoreId for intra-branch transfers");
        }
    }

    public static class SameWarehouse extends RuntimeException {
        public SameWarehouse() {
            super("Source and destination warehouses must be different");
        }
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String transferNo) {
            super("Stock transfer number already exists for this store: " + transferNo);
        }
    }

    public static class InvalidState extends RuntimeException {
        public InvalidState(Long id, String status) {
            super("Stock transfer " + id + " cannot perform this operation from status " + status);
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Stock transfer was modified by another request; reload it and try again (id: " + id + ")");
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
