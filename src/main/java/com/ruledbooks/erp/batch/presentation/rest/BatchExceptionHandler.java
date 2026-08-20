package com.ruledbooks.erp.batch.presentation.rest;

import com.ruledbooks.erp.batch.domain.exception.BatchExceptions;
import com.ruledbooks.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.ruledbooks.erp.batch")
public class BatchExceptionHandler {

    @ExceptionHandler({
            BatchExceptions.ProductNotFound.class,
            BatchExceptions.NotFound.class
    })
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.NOT_FOUND, exception, request);
    }

    @ExceptionHandler(BatchExceptions.AlreadyExists.class)
    public ResponseEntity<ApiErrorResponse> handleAlreadyExists(
            BatchExceptions.AlreadyExists exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.CONFLICT, exception, request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            IllegalArgumentException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParameter(
            MissingServletRequestParameterException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(BatchExceptions.VersionConflict.class)
    public ResponseEntity<ApiErrorResponse> handleVersionConflict(
            BatchExceptions.VersionConflict exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.CONFLICT, exception, request);
    }

    private ResponseEntity<ApiErrorResponse> error(
            HttpStatus status,
            String message,
            HttpServletRequest request
    ) {
        ApiErrorResponse response = ApiErrorResponse.of(
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI()
        );
        return ResponseEntity.status(status).body(response);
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
