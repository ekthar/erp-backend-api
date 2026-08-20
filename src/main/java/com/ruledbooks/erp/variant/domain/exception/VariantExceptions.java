package com.ruledbooks.erp.variant.domain.exception;

public final class VariantExceptions {

    private VariantExceptions() {
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String variantCode) {
            super("Variant code already exists: " + variantCode);
        }
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Variant not found with ID: " + id);
        }
    }

    public static class ProductNotFound extends RuntimeException {
        public ProductNotFound(Long id) {
            super("Product not found in this organization with ID: " + id);
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Variant was modified by another request; reload it and try again (id: " + id + ")");
        }
    }
}
