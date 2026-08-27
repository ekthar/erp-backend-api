package com.none.erp.transfer.presentation.rest;

import com.none.erp.inventory.domain.exception.InventoryExceptions;
import com.none.erp.shared.application.dto.ApiErrorResponse;
import com.none.erp.transfer.domain.exception.StockTransferExceptions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.none.erp.transfer")
public class StockTransferExceptionHandler {

    @ExceptionHandler({
            StockTransferExceptions.NotFound.class,
            StockTransferExceptions.WarehouseNotFound.class,
            StockTransferExceptions.ProductNotFound.class,
            StockTransferExceptions.ProductUnitNotFound.class,
            StockTransferExceptions.ProductBatchNotFound.class,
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
            StockTransferExceptions.DifferentStores.class,
            StockTransferExceptions.SameWarehouse.class,
            StockTransferExceptions.DestinationStoreMismatch.class,
            StockTransferExceptions.BranchTransferSameStore.class,
            StockTransferExceptions.AlreadyExists.class,
            StockTransferExceptions.InvalidState.class,
            StockTransferExceptions.VersionConflict.class,
            InventoryExceptions.InsufficientStock.class,
            InventoryExceptions.VersionConflict.class,
            InventoryExceptions.IdempotencyConflict.class
    })
    public ResponseEntity<ApiErrorResponse> handleConflict(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.CONFLICT, exception, request);
    }

    @ExceptionHandler({
            InventoryExceptions.InvalidQuantity.class,
            IllegalArgumentException.class
    })
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            RuntimeException exception,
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
