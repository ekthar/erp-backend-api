package com.ruledbooks.erp.barcode.domain.exception;

public final class BarcodeExceptions {

    private BarcodeExceptions() {
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String barcode) {
            super("Barcode already exists: " + barcode);
        }
    }

    public static class ProductNotFound extends RuntimeException {
        public ProductNotFound(Long productId) {
            super("Product not found in this organization with ID: " + productId);
        }
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long productId) {
            super("Barcode not found for product ID: " + productId);
        }
    }

    public static class LookupNotFound extends RuntimeException {
        public LookupNotFound(String barcode) {
            super("No product was found for barcode: " + barcode);
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long productId) {
            super("Manual barcode was modified by another request; reload the product and try again (product ID: " + productId + ")");
        }
    }
}
