package com.none.erp.inventory.domain.exception;

public final class InventoryExceptions {

    private InventoryExceptions() {
    }

    public static class WarehouseNotFound extends RuntimeException {
        public WarehouseNotFound(Long id) {
            super("Warehouse not found in this organization with ID: " + id);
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

    public static class BalanceNotFound extends RuntimeException {
        public BalanceNotFound(Long id) {
            super("Inventory balance not found with ID: " + id);
        }
    }

    public static class MovementNotFound extends RuntimeException {
        public MovementNotFound(Long id) {
            super("Inventory movement not found with ID: " + id);
        }
    }

    public static class IdempotencyConflict extends RuntimeException {
        public IdempotencyConflict(String key) {
            super("The idempotency key has already been used with a different movement: " + key);
        }
    }

    public static class AlreadyReversed extends RuntimeException {
        public AlreadyReversed(Long id) {
            super("Inventory movement has already been reversed: " + id);
        }
    }

    public static class InvalidReversal extends RuntimeException {
        public InvalidReversal(String message) {
            super(message);
        }
    }

    public static class InsufficientStock extends RuntimeException {
        public InsufficientStock(Long warehouseId, Long productId) {
            super("Insufficient stock for product " + productId + " in warehouse " + warehouseId);
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Inventory balance was modified by another request; retry the movement (balance id: " + id + ")");
        }
    }

    public static class InvalidQuantity extends RuntimeException {
        public InvalidQuantity() {
            super("Inventory movement quantity must not be zero");
        }

        public InvalidQuantity(String message) {
            super(message);
        }
    }

    /**
     * A reservation release was rejected because no matching reservation exists or
     * it was already consumed. Extends {@link IllegalStateException} so the shared
     * advice maps it to 409 CONFLICT in every module context.
     */
    public static class InsufficientReservation extends IllegalStateException {
        public InsufficientReservation() {
            super("Unable to release inventory reservation: no matching reservation is available");
        }
    }
}
