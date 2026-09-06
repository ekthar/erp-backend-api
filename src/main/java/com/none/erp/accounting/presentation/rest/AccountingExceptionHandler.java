package com.none.erp.accounting.presentation.rest;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps typed accounting exceptions to HTTP responses, reusing the shared
 * {@link ApiErrorResponse}. NotFound -> 404; uniqueness/version/cycle conflicts and
 * accounting-period refusals (overlap, duplicate start, closed/locked period) -> 409;
 * client input errors (invalid/self parent, balance, rule, activation, status
 * transition) -> 400.
 */
@RestControllerAdvice(basePackages = "com.none.erp.accounting")
public class AccountingExceptionHandler {

    @ExceptionHandler(AccountingExceptions.NotFound.class)
    public ResponseEntity<ApiErrorResponse> notFound(RuntimeException e, HttpServletRequest r) {
        return error(HttpStatus.NOT_FOUND, e, r);
    }

    @ExceptionHandler({
            AccountingExceptions.AlreadyExists.class,
            AccountingExceptions.VersionConflict.class,
            AccountingExceptions.Cycle.class,
            AccountingExceptions.InUse.class,
            AccountingExceptions.PeriodOverlap.class,
            AccountingExceptions.PeriodExists.class,
            AccountingExceptions.PeriodClosed.class
    })
    public ResponseEntity<ApiErrorResponse> conflict(RuntimeException e, HttpServletRequest r) {
        return error(HttpStatus.CONFLICT, e, r);
    }

    @ExceptionHandler({
            AccountingExceptions.InvalidParent.class,
            AccountingExceptions.SelfParent.class,
            AccountingExceptions.InactiveAccount.class,
            AccountingExceptions.UnbalancedEntry.class,
            AccountingExceptions.PostingRuleMissing.class,
            AccountingExceptions.IllegalStatusTransition.class
    })
    public ResponseEntity<ApiErrorResponse> badRequest(RuntimeException e, HttpServletRequest r) {
        return error(HttpStatus.BAD_REQUEST, e, r);
    }

    private ResponseEntity<ApiErrorResponse> error(HttpStatus status, RuntimeException e, HttpServletRequest r) {
        return ResponseEntity.status(status)
                .body(ApiErrorResponse.of(status.value(), status.getReasonPhrase(), e.getMessage(), r.getRequestURI()));
    }
}
