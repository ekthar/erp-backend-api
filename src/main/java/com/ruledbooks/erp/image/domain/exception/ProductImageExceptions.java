package com.ruledbooks.erp.image.domain.exception;

public final class ProductImageExceptions {

    private ProductImageExceptions() {
    }

    public static class ProductNotFound extends RuntimeException {
        public ProductNotFound(Long productId) {
            super("Product not found in this organization with ID: " + productId);
        }
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Product image not found with ID: " + id);
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Product image was modified by another request; reload it and try again (id: " + id + ")");
        }
    }

    public static class InvalidUpload extends RuntimeException {
        public InvalidUpload(String message) {
            super(message);
        }
    }
}
