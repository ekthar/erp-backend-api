package com.jvjhs.erp.category.presentation.rest;

import com.jvjhs.erp.category.domain.exception.CategoryExceptions;
import com.jvjhs.erp.shared.application.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice(basePackages="com.jvjhs.erp.category")
public class CategoryExceptionHandler {
    @ExceptionHandler({CategoryExceptions.NotFound.class}) public ResponseEntity<ApiErrorResponse> notFound(RuntimeException e,HttpServletRequest r){return error(HttpStatus.NOT_FOUND,e,r);}
    @ExceptionHandler({CategoryExceptions.AlreadyExists.class,CategoryExceptions.VersionConflict.class,CategoryExceptions.InvalidParent.class,CategoryExceptions.SelfParent.class,CategoryExceptions.Cycle.class}) public ResponseEntity<ApiErrorResponse> conflict(RuntimeException e,HttpServletRequest r){return error(HttpStatus.CONFLICT,e,r);}
    private ResponseEntity<ApiErrorResponse> error(HttpStatus s,RuntimeException e,HttpServletRequest r){return ResponseEntity.status(s).body(ApiErrorResponse.of(s.value(),s.getReasonPhrase(),e.getMessage(),r.getRequestURI()));}
}
