package com.none.erp.licensing.presentation.rest;

import com.none.erp.licensing.domain.exception.LicensingExceptions;
import com.none.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps typed licensing exceptions to HTTP responses: not-found -> 404, conflicts and quota rejections -> 409,
 * and invalid licenses (malformed, tampered, expired, hardware mismatch when treated as a
 * client error) -> 400.
 */
@RestControllerAdvice(basePackages = "com.none.erp.licensing")
public class LicensingExceptionHandler {

    @ExceptionHandler(LicensingExceptions.NotFound.class)
    public ResponseEntity<ApiErrorResponse> notFound(RuntimeException e, HttpServletRequest r) {
        return error(HttpStatus.NOT_FOUND, e, r);
    }

    @ExceptionHandler({LicensingExceptions.Conflict.class, LicensingExceptions.QuotaExceeded.class})
    public ResponseEntity<ApiErrorResponse> conflict(RuntimeException e, HttpServletRequest r) {
        return error(HttpStatus.CONFLICT, e, r);
    }

    @ExceptionHandler(LicensingExceptions.InvalidLicense.class)
    public ResponseEntity<ApiErrorResponse> invalidLicense(RuntimeException e, HttpServletRequest r) {
        return error(HttpStatus.BAD_REQUEST, e, r);
    }

    private ResponseEntity<ApiErrorResponse> error(HttpStatus status, RuntimeException e, HttpServletRequest r) {
        return ResponseEntity.status(status)
                .body(ApiErrorResponse.of(status.value(), status.getReasonPhrase(), e.getMessage(), r.getRequestURI()));
    }
}
