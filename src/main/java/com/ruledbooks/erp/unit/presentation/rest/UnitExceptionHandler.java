package com.ruledbooks.erp.unit.presentation.rest;

import com.ruledbooks.erp.shared.application.dto.ApiErrorResponse;
import com.ruledbooks.erp.unit.domain.exception.UnitAlreadyExistsException;
import com.ruledbooks.erp.unit.domain.exception.UnitNotFoundException;
import com.ruledbooks.erp.unit.domain.exception.UnitVersionConflictException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.ruledbooks.erp.unit")
public class UnitExceptionHandler {

    @ExceptionHandler(UnitNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleUnitNotFound(
            UnitNotFoundException ex,
            HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(UnitAlreadyExistsException.class)
    public ResponseEntity<ApiErrorResponse> handleUnitAlreadyExists(
            UnitAlreadyExistsException ex,
            HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(UnitVersionConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleVersionConflict(
            UnitVersionConflictException ex,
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
