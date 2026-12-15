package com.none.erp.accounting.voucher.presentation.rest;

import com.none.erp.accounting.voucher.domain.exception.VoucherExceptions;
import com.none.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps typed voucher exceptions to HTTP responses, reusing the shared
 * {@link ApiErrorResponse}. InvalidVoucher -> 400; NotFound -> 404;
 * StatusConflict / VersionConflict -> 409. Posting-engine errors (unbalanced
 * entry, inactive account) are mapped by the accounting-module advice, which also
 * covers this package.
 */
@RestControllerAdvice(basePackages = "com.none.erp.accounting.voucher")
public class VoucherExceptionHandler {

    @ExceptionHandler(VoucherExceptions.InvalidVoucher.class)
    public ResponseEntity<ApiErrorResponse> badRequest(RuntimeException e, HttpServletRequest r) {
        return error(HttpStatus.BAD_REQUEST, e, r);
    }

    @ExceptionHandler(VoucherExceptions.NotFound.class)
    public ResponseEntity<ApiErrorResponse> notFound(RuntimeException e, HttpServletRequest r) {
        return error(HttpStatus.NOT_FOUND, e, r);
    }

    @ExceptionHandler({
            VoucherExceptions.StatusConflict.class,
            VoucherExceptions.VersionConflict.class
    })
    public ResponseEntity<ApiErrorResponse> conflict(RuntimeException e, HttpServletRequest r) {
        return error(HttpStatus.CONFLICT, e, r);
    }

    private ResponseEntity<ApiErrorResponse> error(HttpStatus status, RuntimeException e, HttpServletRequest r) {
        return ResponseEntity.status(status)
                .body(ApiErrorResponse.of(status.value(), status.getReasonPhrase(), e.getMessage(), r.getRequestURI()));
    }
}
