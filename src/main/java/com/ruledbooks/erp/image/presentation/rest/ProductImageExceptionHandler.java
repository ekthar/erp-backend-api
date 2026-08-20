package com.ruledbooks.erp.image.presentation.rest;

import com.ruledbooks.erp.image.domain.exception.ProductImageExceptions;
import com.ruledbooks.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.ruledbooks.erp.image")
public class ProductImageExceptionHandler {

    @ExceptionHandler({
            ProductImageExceptions.ProductNotFound.class,
            ProductImageExceptions.NotFound.class
    })
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.NOT_FOUND, exception, request);
    }

    @ExceptionHandler(ProductImageExceptions.VersionConflict.class)
    public ResponseEntity<ApiErrorResponse> handleVersionConflict(
            ProductImageExceptions.VersionConflict exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.CONFLICT, exception, request);
    }

    @ExceptionHandler(ProductImageExceptions.InvalidUpload.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidUpload(
            ProductImageExceptions.InvalidUpload exception,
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
