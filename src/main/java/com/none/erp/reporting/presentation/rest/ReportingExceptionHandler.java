package com.none.erp.reporting.presentation.rest;

import com.none.erp.shared.application.dto.ApiErrorResponse;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Per-module error handling for the reporting module, mapping reporting-relevant exceptions to
 * the shared {@link ApiErrorResponse}. Mirrors {@code InventoryExceptionHandler}: bad input and
 * validation map to 400, and the missing-org context maps to 400 (a client must present an org
 * context for a scoped read).
 */
@RestControllerAdvice(basePackages = "com.none.erp.reporting")
public class ReportingExceptionHandler {

    @ExceptionHandler(MissingOrganizationContextException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingOrganization(
            MissingOrganizationContextException exception,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(
            ConstraintViolationException exception,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            IllegalArgumentException exception,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    private ResponseEntity<ApiErrorResponse> error(HttpStatus status, String message, HttpServletRequest request) {
        ApiErrorResponse response = ApiErrorResponse.of(
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI());
        return ResponseEntity.status(status).body(response);
    }
}
