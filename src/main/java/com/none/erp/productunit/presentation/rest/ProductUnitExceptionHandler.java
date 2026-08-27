package com.none.erp.productunit.presentation.rest;

import com.none.erp.shared.application.dto.ApiErrorResponse;
import com.none.erp.productunit.domain.exception.ProductUnitExceptions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.none.erp.productunit")
public class ProductUnitExceptionHandler {

    @ExceptionHandler({
            ProductUnitExceptions.NotFound.class,
            ProductUnitExceptions.ProductNotFound.class,
            ProductUnitExceptions.UnitNotFound.class
    })
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.NOT_FOUND, exception, request);
    }

    @ExceptionHandler({
            ProductUnitExceptions.AlreadyExists.class,
            ProductUnitExceptions.VersionConflict.class,
            ProductUnitExceptions.BaseUnitConflict.class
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
