package com.none.erp.purchasing.presentation.rest;

import com.none.erp.purchasing.domain.exception.PurchasingExceptions;
import com.none.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = PurchaseOrderController.class)
public class PurchasingExceptionHandler {

    @ExceptionHandler({PurchasingExceptions.OrderNotFound.class, PurchasingExceptions.ReceiptNotFound.class})
    public ResponseEntity<ApiErrorResponse> handleNotFound(RuntimeException exception, HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler({PurchasingExceptions.InvalidOrderState.class, PurchasingExceptions.VersionConflict.class,
            PurchasingExceptions.OverReceiptNotAuthorized.class})
    public ResponseEntity<ApiErrorResponse> handleConflict(RuntimeException exception, HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, exception.getMessage(), request);
    }

    @ExceptionHandler({PurchasingExceptions.ValidationFailed.class, PurchasingExceptions.DuplicateLines.class,
            PurchasingExceptions.InvoiceNumberExists.class, PurchasingExceptions.ReferenceViolation.class})
    public ResponseEntity<ApiErrorResponse> handleBadRequest(RuntimeException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String message, HttpServletRequest request) {
        return ResponseEntity.status(status).body(ApiErrorResponse.of(
                status.value(), status.getReasonPhrase(), message, request.getRequestURI()));
    }
}
