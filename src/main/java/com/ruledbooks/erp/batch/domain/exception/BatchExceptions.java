package com.ruledbooks.erp.batch.domain.exception;

public final class BatchExceptions {

    private BatchExceptions() {
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String batchNo) {
            super("Batch number already exists for this product: " + batchNo);
        }
    }

    public static class ProductNotFound extends RuntimeException {
        public ProductNotFound(Long productId) {
            super("Product not found in this organization with ID: " + productId);
        }
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Batch not found with ID: " + id);
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Batch was modified by another request; reload it and try again (id: " + id + ")");
        }
    }
}
