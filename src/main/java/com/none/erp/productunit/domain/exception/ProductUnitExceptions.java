package com.none.erp.productunit.domain.exception;

public final class ProductUnitExceptions {

    private ProductUnitExceptions() {
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Product unit not found with ID: " + id);
        }
    }

    public static class ProductNotFound extends RuntimeException {
        public ProductNotFound(Long productId) {
            super("Product not found in this organization with ID: " + productId);
        }
    }

    public static class UnitNotFound extends RuntimeException {
        public UnitNotFound(Long unitId) {
            super("Unit not found in this organization with ID: " + unitId);
        }
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(Long productId, Long unitId) {
            super("Product unit already exists for product " + productId + " and unit " + unitId);
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Product unit was modified by another request; reload it and try again (id: " + id + ")");
        }
    }

    public static class BaseUnitConflict extends RuntimeException {
        public BaseUnitConflict(String message) {
            super(message);
        }
    }
}
