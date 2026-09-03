package com.none.erp.task.presentation.rest;

import com.none.erp.shared.application.dto.ApiErrorResponse;
import com.none.erp.task.domain.exception.TaskExceptions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.none.erp.task")
public class TaskExceptionHandler {

    @ExceptionHandler(TaskExceptions.NotFound.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            TaskExceptions.NotFound exception,
            HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler(TaskExceptions.Conflict.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(
            TaskExceptions.Conflict exception,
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
