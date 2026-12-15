package com.none.erp.tax.gstr.presentation.rest;

import com.none.erp.shared.application.dto.ApiErrorResponse;
import com.none.erp.tax.gstr.domain.exception.GstrExceptions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Error mapping for the GSTR toolkit endpoints. */
@RestControllerAdvice(basePackageClasses = GstrController.class)
public class GstrExceptionHandler {

    @ExceptionHandler({GstrExceptions.ImportParseFailed.class, GstrExceptions.ValidationFailed.class})
    public ResponseEntity<ApiErrorResponse> handleBadRequest(RuntimeException exception,
                                                             HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(GstrExceptions.ImportNotFound.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(RuntimeException exception,
                                                           HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler(GstrExceptions.ImportAlreadyReconciled.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(RuntimeException exception,
                                                           HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, exception.getMessage(), request);
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String message,
                                                      HttpServletRequest request) {
        return ResponseEntity.status(status).body(ApiErrorResponse.of(
                status.value(), status.getReasonPhrase(), message, request.getRequestURI()));
    }
}
