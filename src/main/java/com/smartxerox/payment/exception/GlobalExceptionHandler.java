package com.smartxerox.payment.exception;

import com.smartxerox.payment.client.PaymentExternalServiceException;
import com.smartxerox.payment.service.PaymentAccessException;
import com.smartxerox.payment.service.PaymentConflictException;
import com.smartxerox.payment.service.PaymentInvalidException;
import com.smartxerox.payment.service.PaymentNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(PaymentNotFoundException.class)
    ResponseEntity<ApiError> notFound(Exception e) { return error(HttpStatus.NOT_FOUND, e.getMessage()); }
    @ExceptionHandler(PaymentAccessException.class)
    ResponseEntity<ApiError> unauthorized(Exception e) { return error(HttpStatus.UNAUTHORIZED, e.getMessage()); }
    @ExceptionHandler(PaymentConflictException.class)
    ResponseEntity<ApiError> conflict(Exception e) { return error(HttpStatus.CONFLICT, e.getMessage()); }
    @ExceptionHandler(PaymentInvalidException.class)
    ResponseEntity<ApiError> invalid(Exception e) { return error(HttpStatus.BAD_REQUEST, e.getMessage()); }
    @ExceptionHandler(PaymentExternalServiceException.class)
    ResponseEntity<ApiError> external(Exception e) { return error(HttpStatus.BAD_GATEWAY, "A dependent service failed. Please retry."); }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream().map(x -> x.getField() + ": " + x.getDefaultMessage()).collect(Collectors.joining("; "));
        return error(HttpStatus.BAD_REQUEST, message);
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception e) { return error(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error"); }
    private ResponseEntity<ApiError> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), message));
    }
}
