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
}
