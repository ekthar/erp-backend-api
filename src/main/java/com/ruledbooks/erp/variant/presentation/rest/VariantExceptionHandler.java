package com.ruledbooks.erp.variant.presentation.rest;

import com.ruledbooks.erp.shared.application.dto.ApiErrorResponse;
import com.ruledbooks.erp.variant.domain.exception.VariantExceptions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.ruledbooks.erp.variant")
public class VariantExceptionHandler {

    @ExceptionHandler(VariantExceptions.NotFound.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            VariantExceptions.NotFound exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.NOT_FOUND, exception, request);
    }

    @ExceptionHandler(VariantExceptions.ProductNotFound.class)
    public ResponseEntity<ApiErrorResponse> handleProductNotFound(
            VariantExceptions.ProductNotFound exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.NOT_FOUND, exception, request);
    }

    @ExceptionHandler({
            VariantExceptions.AlreadyExists.class,
            VariantExceptions.VersionConflict.class
    })
    public ResponseEntity<ApiErrorResponse> handleConflict(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.CONFLICT, exception, request);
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
