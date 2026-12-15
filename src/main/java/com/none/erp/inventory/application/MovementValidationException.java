package com.none.erp.inventory.application;

/**
 * Thrown by {@code InventoryMovementService} when a movement posting is rejected by a
 * business rule that can never succeed on retry — invalid scope, unknown product or
 * warehouse, malformed quantity, or negative stock where it is not allowed. Callers
 * that retry work, such as the offline synchronization processor, treat this as a
 * permanent failure; other runtime failures may be transient.
 */
public class MovementValidationException extends RuntimeException {

    public MovementValidationException(String message) {
        super(message);
    }

    public MovementValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
