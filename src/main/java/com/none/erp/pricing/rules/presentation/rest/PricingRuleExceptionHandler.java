package com.none.erp.pricing.rules.presentation.rest;

import com.none.erp.pricing.rules.domain.exception.PricingRuleExceptions;
import com.none.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Exception advice scoped to the pricing rules subpackage only: DSL/field
 * validation answers 400, unknown rules 404, business conflicts and optimistic
 * lock failures 409.
 */
@RestControllerAdvice(basePackages = "com.none.erp.pricing.rules")
public class PricingRuleExceptionHandler {

    @ExceptionHandler({PricingRuleExceptions.InvalidRule.class, IllegalArgumentException.class})
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.BAD_REQUEST, exception, request);
    }

    @ExceptionHandler(PricingRuleExceptions.NotFound.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            PricingRuleExceptions.NotFound exception,
            HttpServletRequest request
    ) {
        return error(HttpStatus.NOT_FOUND, exception, request);
    }

    @ExceptionHandler({PricingRuleExceptions.Conflict.class, PricingRuleExceptions.VersionConflict.class})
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
