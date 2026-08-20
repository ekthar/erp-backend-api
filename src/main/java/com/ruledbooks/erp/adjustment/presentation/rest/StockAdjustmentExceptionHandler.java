package com.ruledbooks.erp.adjustment.presentation.rest;

import com.ruledbooks.erp.adjustment.domain.exception.StockAdjustmentExceptions;
import com.ruledbooks.erp.inventory.domain.exception.InventoryExceptions;
import com.ruledbooks.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.ruledbooks.erp.adjustment")
public class StockAdjustmentExceptionHandler {

    @ExceptionHandler({
            StockAdjustmentExceptions.NotFound.class,
            StockAdjustmentExceptions.WarehouseNotFound.class,
            StockAdjustmentExceptions.ProductNotFound.class,
            StockAdjustmentExceptions.ProductUnitNotFound.class,
            StockAdjustmentExceptions.ProductBatchNotFound.class,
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
            StockAdjustmentExceptions.AlreadyExists.class,
            StockAdjustmentExceptions.InvalidState.class,
            StockAdjustmentExceptions.EmptyVariance.class,
            StockAdjustmentExceptions.VersionConflict.class,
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
