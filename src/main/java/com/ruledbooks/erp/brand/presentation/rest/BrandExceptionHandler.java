package com.ruledbooks.erp.brand.presentation.rest;

import com.ruledbooks.erp.brand.domain.exception.BrandExceptions;
import com.ruledbooks.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.ruledbooks.erp.brand")
public class BrandExceptionHandler {

    @ExceptionHandler(BrandExceptions.NotFound.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            BrandExceptions.NotFound ex,
            HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler({BrandExceptions.AlreadyExists.class, BrandExceptions.VersionConflict.class})
    public ResponseEntity<ApiErrorResponse> handleConflict(
            RuntimeException ex,
            HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    private ResponseEntity<ApiErrorResponse> error(
            HttpStatus status,
            String message,
            HttpServletRequest request) {
        ApiErrorResponse response = ApiErrorResponse.of(
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI()
        );
        return ResponseEntity.status(status).body(response);
    }
}