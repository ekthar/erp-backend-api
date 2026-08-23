package com.jvjhs.erp.tax.presentation.rest;

import com.jvjhs.erp.shared.application.dto.ApiErrorResponse;
import com.jvjhs.erp.tax.domain.exception.TaxExceptions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = TaxController.class)
public class TaxExceptionHandler {

    @ExceptionHandler({TaxExceptions.RegistrationNotFound.class, TaxExceptions.CategoryNotFound.class,
            TaxExceptions.DocumentNotFound.class})
    public ResponseEntity<ApiErrorResponse> handleNotFound(RuntimeException exception, HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler({TaxExceptions.VersionConflict.class, TaxExceptions.InvalidDocumentState.class,
            TaxExceptions.DocumentAlreadyExists.class, TaxExceptions.RateOverlap.class,
            TaxExceptions.DuplicateCode.class, TaxExceptions.SubmissionExists.class})
    public ResponseEntity<ApiErrorResponse> handleConflict(RuntimeException exception, HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, exception.getMessage(), request);
    }

    @ExceptionHandler(TaxExceptions.ValidationFailed.class)
    public ResponseEntity<ApiErrorResponse> handleBadRequest(RuntimeException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(TaxExceptions.ProviderNotConfigured.class)
    public ResponseEntity<ApiErrorResponse> handleProviderNotConfigured(RuntimeException exception, HttpServletRequest request) {
        return response(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage(), request);
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String message, HttpServletRequest request) {
        return ResponseEntity.status(status).body(ApiErrorResponse.of(
                status.value(), status.getReasonPhrase(), message, request.getRequestURI()));
    }
}
