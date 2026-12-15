package com.none.erp.shared.infrastructure.exception;

import com.none.erp.shared.application.dto.ApiErrorResponse;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import org.jooq.exception.IntegrityConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ExpiredJwtException.class)
    public ResponseEntity<ApiErrorResponse> handleExpiredJwt(
            ExpiredJwtException exception,
            HttpServletRequest request
    ) {
        return responseWithCode(
                HttpStatus.UNAUTHORIZED,
                "JWT token has expired. Please refresh your token.",
                "TOKEN_EXPIRED",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(JwtException.class)
    public ResponseEntity<ApiErrorResponse> handleJwt(
            JwtException exception,
            HttpServletRequest request
    ) {
        return responseWithCode(
                HttpStatus.UNAUTHORIZED,
                "Invalid authentication token signature or format.",
                "INVALID_TOKEN",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            MethodArgumentNotValidException exception,
            HttpServletRequest request
    ) {
        Map<String, String> errors = new HashMap<>();
        for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
            errors.put(fieldError.getField(), fieldError.getDefaultMessage());
        }

        return ResponseEntity.badRequest().body(ApiErrorResponse.of(
                HttpStatus.BAD_REQUEST.value(),
                "Validation Failed",
                "One or more request fields are invalid.",
                request.getRequestURI(),
                errors
        ));
    }

    /**
     * Licensing subscription gate: thrown by {@code LicensingContract.assertSubscriptionAllowsTransactions}
     * (e.g. from sale draft creation) when the tenant's subscription state blocks new
     * transactions. 409 CONFLICT, same semantics as the licensing module's own QuotaExceeded.
     */
    @ExceptionHandler(com.none.erp.licensing.domain.exception.LicensingExceptions.SubscriptionExpired.class)
    public ResponseEntity<ApiErrorResponse> handleSubscriptionExpired(
            com.none.erp.licensing.domain.exception.LicensingExceptions.SubscriptionExpired exception,
            HttpServletRequest request
    ) {
        log.info("Subscription gate blocked operation at {}: {}", request.getRequestURI(), exception.getMessage());
        return response(
                HttpStatus.CONFLICT,
                exception.getMessage(),
                request.getRequestURI()
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(
            IllegalArgumentException exception,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.BAD_REQUEST,
                exception.getMessage(),
                request.getRequestURI()
        );
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalState(
            IllegalStateException exception,
            HttpServletRequest request
    ) {
        log.warn("Business operation rejected at {}: {}", request.getRequestURI(), exception.getMessage());
        return response(
                HttpStatus.CONFLICT,
                exception.getMessage(),
                request.getRequestURI()
        );
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingRequestHeader(
            MissingRequestHeaderException exception,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.BAD_REQUEST,
                exception.getMessage(),
                request.getRequestURI()
        );
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingRequestParameter(
            MissingServletRequestParameterException exception,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.BAD_REQUEST,
                "Missing required request parameter: " + exception.getParameterName(),
                request.getRequestURI()
        );
    }

    @ExceptionHandler(org.springframework.web.multipart.support.MissingServletRequestPartException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingRequestPart(
            org.springframework.web.multipart.support.MissingServletRequestPartException exception,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.BAD_REQUEST,
                "Missing required file parameter: '" + exception.getRequestPartName() + "' must be provided.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ApiErrorResponse> handleMultipart(
            MultipartException exception,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.BAD_REQUEST,
                "Invalid multipart request: a 'file' part must be provided.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException exception,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.BAD_REQUEST,
                "Invalid value for parameter '" + exception.getName() + "'.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(jakarta.validation.ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(
            jakarta.validation.ConstraintViolationException exception,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.BAD_REQUEST,
                "Request validation failed: " + exception.getMessage(),
                request.getRequestURI()
        );
    }

//    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
//    public ResponseEntity<ApiErrorResponse> handleUnsupportedMediaType(
//            HttpMediaTypeNotSupportedException exception,
//            HttpServletRequest request
//    ) {
//        return response(
//                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
//                exception.getMessage(),
//                request.getRequestURI()
//        );
//    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthentication(
            AuthenticationException exception,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.UNAUTHORIZED,
                "Authentication is required to access this resource.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler({
            OptimisticLockingFailureException.class,
            jakarta.persistence.OptimisticLockException.class
    })
    public ResponseEntity<ApiErrorResponse> handleOptimisticLocking(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        log.warn("Optimistic locking conflict at {}: {}", request.getRequestURI(), exception.getMessage());
        return response(
                HttpStatus.CONFLICT,
                "The record was modified by another request. Please reload it and try again.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleMalformedRequest(
            HttpMessageNotReadableException exception,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.BAD_REQUEST,
                "Malformed JSON request body or invalid data formats.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(MissingOrganizationContextException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingOrganizationContext(
            MissingOrganizationContextException exception,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.UNAUTHORIZED,
                exception.getMessage(),
                request.getRequestURI()
        );
    }

    @ExceptionHandler(IntegrityConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleIntegrityConstraintViolation(
            IntegrityConstraintViolationException exception,
            HttpServletRequest request
    ) {
        log.warn("Database constraint violation at {}: {}", request.getRequestURI(), exception.getMessage());
        return response(
                HttpStatus.CONFLICT,
                "The operation could not be completed because it violates a database constraint.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateKey(
            DuplicateKeyException exception,
            HttpServletRequest request
    ) {
        log.warn("Duplicate key rejected at {}: {}", request.getRequestURI(), exception.getMessage());
        return response(
                HttpStatus.CONFLICT,
                "A record with this identifier already exists.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(org.jooq.exception.DataAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleJooqDataAccess(
            org.jooq.exception.DataAccessException exception,
            HttpServletRequest request
    ) {
        log.error("jOOQ database error at {}", request.getRequestURI(), exception);
        return response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "A database error occurred while processing your request.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleSpringDataAccess(
            org.springframework.dao.DataAccessException exception,
            HttpServletRequest request
    ) {
        log.error("Spring database error at {}", request.getRequestURI(), exception);
        return response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "A database error occurred while processing your request.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler({AuthorizationDeniedException.class, AccessDeniedException.class})
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(
            Exception exception,
            HttpServletRequest request
    ) {
        log.warn("Access denied at {}: {}", request.getRequestURI(), exception.getMessage());
        return response(
                HttpStatus.FORBIDDEN,
                "Access Denied: You do not have permission to execute this operation.",
                request.getRequestURI()
        );
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingResource(
            NoResourceFoundException exception
    ) {
        return response(
                HttpStatus.NOT_FOUND,
                "The requested resource or endpoint was not found: " + exception.getResourcePath(),
                exception.getResourcePath()
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(
            Exception exception,
            HttpServletRequest request
    ) {
        log.error("Unhandled exception at {}", request.getRequestURI(), exception);
        return response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected internal error occurred.",
                request.getRequestURI()
        );
    }

    private ResponseEntity<ApiErrorResponse> response(
            HttpStatus status,
            String message,
            String path
    ) {
        return ResponseEntity.status(status).body(
                ApiErrorResponse.of(status.value(), status.getReasonPhrase(), message, path)
        );
    }

    private ResponseEntity<ApiErrorResponse> responseWithCode(
            HttpStatus status,
            String message,
            String code,
            String path
    ) {
        return ResponseEntity.status(status).body(
                ApiErrorResponse.of(status.value(), status.getReasonPhrase(), message, path, code)
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrityViolationException(
            DataIntegrityViolationException exception,
            HttpServletRequest request
    ) {
        log.error("Database constraint violation at {}: {}", request.getRequestURI(), exception.getMostSpecificCause().getMessage());

        String userMessage = "The operation could not be completed because it violates a database constraint.";
        // Optional: Extract specific foreign key or unique constraint context
        String causeMessage = exception.getMostSpecificCause().getMessage();
        if (causeMessage != null && causeMessage.toLowerCase().contains("foreign key constraint")) {
            userMessage = "The referenced resource or record does not exist, or it is currently linked to other active records.";
        }
        return response(
                HttpStatus.CONFLICT,
                userMessage,
                request.getRequestURI()
        );
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleHttpRequestMethodNotSupportedException(
            HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request
    ) {
        String supportedMethods = ex.getSupportedHttpMethods() != null
                ? ex.getSupportedHttpMethods().toString()
                : "none";

        String detailMessage = String.format(
                "HTTP method '%s' is not supported for this endpoint. Supported method(s): %s",
                ex.getMethod(),
                supportedMethods
        );

        ApiErrorResponse errorResponse = new ApiErrorResponse(
                Instant.now(),
                HttpStatus.METHOD_NOT_ALLOWED.value(),
                HttpStatus.METHOD_NOT_ALLOWED.getReasonPhrase(),
                detailMessage,
                request.getRequestURI(),
                null,
                null
        );

        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(errorResponse);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleHttpMediaTypeNotSupportedException(
            HttpMediaTypeNotSupportedException ex,
            HttpServletRequest request
    ) {
        String detailMessage = String.format(
                "Content-Type '%s' is not supported. Supported media types are: %s",
                ex.getContentType(),
                ex.getSupportedMediaTypes()
        );

        ApiErrorResponse errorResponse = new ApiErrorResponse(
                Instant.now(),
                HttpStatus.UNSUPPORTED_MEDIA_TYPE.value(),
                HttpStatus.UNSUPPORTED_MEDIA_TYPE.getReasonPhrase(),
                detailMessage,
                request.getRequestURI(),
                null,
                null
        );

        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(errorResponse);
    }
}
