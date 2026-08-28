package com.none.erp.report.api.controller;

import com.none.erp.report.domain.exception.ReportExceptions;
import com.none.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Per-module error advice for the report engine. Maps the typed report exceptions
 * to stable HTTP statuses via the shared {@link ApiErrorResponse} envelope,
 * mirroring the inventory module's handler:
 * <ul>
 *   <li>validation / whitelist -&gt; 400</li>
 *   <li>forbidden -&gt; 403</li>
 *   <li>not found -&gt; 404</li>
 *   <li>version conflict -&gt; 409</li>
 * </ul>
 */
@RestControllerAdvice(basePackages = "com.none.erp.report")
public class ReportExceptionHandler {

    @ExceptionHandler(ReportExceptions.ReportValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            ReportExceptions.ReportValidationException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.BAD_REQUEST, exception, request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            IllegalArgumentException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.BAD_REQUEST, exception, request);
    }

    @ExceptionHandler(ReportExceptions.ReportAccessDenied.class)
    public ResponseEntity<ApiErrorResponse> handleForbidden(
            ReportExceptions.ReportAccessDenied exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.FORBIDDEN, exception, request);
    }

    @ExceptionHandler(ReportExceptions.DefinitionNotFound.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            ReportExceptions.DefinitionNotFound exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.NOT_FOUND, exception, request);
    }

    @ExceptionHandler(ReportExceptions.VersionConflict.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(
            ReportExceptions.VersionConflict exception,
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
