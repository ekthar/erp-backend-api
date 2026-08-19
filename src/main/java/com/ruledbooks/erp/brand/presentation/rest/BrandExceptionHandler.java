package com.ruledbooks.erp.brand.presentation.rest;

import com.ruledbooks.erp.brand.domain.exception.BrandExceptions;
import com.ruledbooks.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice(basePackages="com.ruledbooks.erp.brand")
public class BrandExceptionHandler {
    @ExceptionHandler({BrandExceptions.NotFound.class}) public ResponseEntity<ApiErrorResponse> notFound(RuntimeException e,HttpServletRequest r){return error(HttpStatus.NOT_FOUND,e,r);}
    @ExceptionHandler({BrandExceptions.AlreadyExists.class,BrandExceptions.VersionConflict.class}) public ResponseEntity<ApiErrorResponse> conflict(RuntimeException e,HttpServletRequest r){return error(HttpStatus.CONFLICT,e,r);}
    private ResponseEntity<ApiErrorResponse> error(HttpStatus s,RuntimeException e,HttpServletRequest r){return ResponseEntity.status(s).body(ApiErrorResponse.of(s.value(),s.getReasonPhrase(),e.getMessage(),r.getRequestURI()));}
}
