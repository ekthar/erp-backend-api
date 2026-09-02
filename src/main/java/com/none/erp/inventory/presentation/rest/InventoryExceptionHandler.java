package com.none.erp.inventory.presentation.rest;

import com.none.erp.inventory.domain.exception.InventoryExceptions;
import com.none.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.none.erp.inventory")
public class InventoryExceptionHandler {

    @ExceptionHandler({
            InventoryExceptions.WarehouseNotFound.class,
            InventoryExceptions.ProductNotFound.class,
            InventoryExceptions.ProductUnitNotFound.class,
            InventoryExceptions.ProductBatchNotFound.class,
            InventoryExceptions.BalanceNotFound.class,
            InventoryExceptions.MovementNotFound.class
    })
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.NOT_FOUND, exception, request);
    }

    @ExceptionHandler({
            InventoryExceptions.IdempotencyConflict.class,
            InventoryExceptions.AlreadyReversed.class,
            InventoryExceptions.InvalidReversal.class,
            InventoryExceptions.InsufficientStock.class,
            InventoryExceptions.InsufficientReservation.class,
            InventoryExceptions.VersionConflict.class
    })
    public ResponseEntity<ApiErrorResponse> handleConflict(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.CONFLICT, exception, request);
    }

    @ExceptionHandler(InventoryExceptions.InvalidQuantity.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidQuantity(
            InventoryExceptions.InvalidQuantity exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.BAD_REQUEST, exception, request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            IllegalArgumentException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.BAD_REQUEST, exception, request);
    }

    private ResponseEntity<ApiErrorResponse> error(
            HttpStatus status,
            RuntimeException exception,
            HttpServletRequest request
    ) {
        ApiErrorResponse response = ApiErrorResponse.of(
                status.value(),
                status.getReasonPhrase(),
                exception.getMessage(),
                request.getRequestURI()
        );
        return ResponseEntity.status(status).body(response);
    }
}
