package com.ruledbooks.erp.sale.presentation.rest;

import com.ruledbooks.erp.sale.domain.exception.SaleExceptions;
import com.ruledbooks.erp.shared.application.dto.ApiErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class SaleExceptionHandler {
    @ExceptionHandler(SaleExceptions.NotFound.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(SaleExceptions.NotFound exception, HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler({SaleExceptions.Conflict.class, SaleExceptions.VersionConflict.class,
            SaleExceptions.InvalidState.class, SaleExceptions.StalePrice.class,
            SaleExceptions.PaymentFailed.class})
    public ResponseEntity<ApiErrorResponse> handleConflict(RuntimeException exception, HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, exception.getMessage(), request);
    }

    @ExceptionHandler({SaleExceptions.InvalidLine.class, SaleExceptions.SessionNotFound.class,
            SaleExceptions.SessionClosed.class})
    public ResponseEntity<ApiErrorResponse> handleBadRequest(RuntimeException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String message, HttpServletRequest request) {
        return ResponseEntity.status(status).body(ApiErrorResponse.of(
                status.value(), status.getReasonPhrase(), message, request.getRequestURI()));
    }
}
