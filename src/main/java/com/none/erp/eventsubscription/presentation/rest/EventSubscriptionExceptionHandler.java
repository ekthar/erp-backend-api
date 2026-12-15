package com.none.erp.eventsubscription.presentation.rest;

import com.none.erp.shared.application.dto.ApiErrorResponse;
import com.none.erp.eventsubscription.domain.exception.EventSubscriptionExceptions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.none.erp.eventsubscription")
public class EventSubscriptionExceptionHandler {

    @ExceptionHandler(EventSubscriptionExceptions.NotFound.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            EventSubscriptionExceptions.NotFound exception,
            HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler({
            EventSubscriptionExceptions.AlreadyExists.class,
            EventSubscriptionExceptions.Conflict.class
    })
    public ResponseEntity<ApiErrorResponse> handleConflict(
            RuntimeException exception,
            HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, exception.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            IllegalArgumentException exception,
            HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    private ResponseEntity<ApiErrorResponse> error(
            HttpStatus status,
            String message,
            HttpServletRequest request) {
        return ResponseEntity.status(status).body(
                ApiErrorResponse.of(status.value(), status.getReasonPhrase(), message, request.getRequestURI()));
    }
}
