package com.ruledbooks.erp.customer.presentation.rest;

import com.ruledbooks.erp.coupon.domain.exception.CouponExceptions;
import com.ruledbooks.erp.customer.domain.exception.CustomerExceptions;
import com.ruledbooks.erp.loyalty.domain.exception.LoyaltyExceptions;
import com.ruledbooks.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class CustomerExceptionHandler {
    @ExceptionHandler({CustomerExceptions.NotFound.class, LoyaltyExceptions.NotFound.class, CouponExceptions.NotFound.class})
    public ResponseEntity<ApiErrorResponse> notFound(RuntimeException e, HttpServletRequest r) { return response(HttpStatus.NOT_FOUND, e.getMessage(), r); }
    @ExceptionHandler({CustomerExceptions.AlreadyExists.class, CustomerExceptions.Conflict.class, CustomerExceptions.VersionConflict.class, LoyaltyExceptions.Conflict.class, CouponExceptions.AlreadyExists.class, CouponExceptions.Conflict.class})
    public ResponseEntity<ApiErrorResponse> conflict(RuntimeException e, HttpServletRequest r) { return response(HttpStatus.CONFLICT, e.getMessage(), r); }
    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String message, HttpServletRequest request) { return ResponseEntity.status(status).body(ApiErrorResponse.of(status.value(), status.getReasonPhrase(), message, request.getRequestURI())); }
}
