package com.payments.orchestration.exception;

import com.payments.orchestration.dto.ErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * Global exception handler mapping the payment orchestration exception hierarchy
 * to consistent HTTP error responses.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(PaymentNotFoundException.class)
    public ResponseEntity<ErrorResponse> handlePaymentNotFound(PaymentNotFoundException ex) {
        return buildResponse(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage());
    }

    @ExceptionHandler(InvalidPaymentMethodException.class)
    public ResponseEntity<ErrorResponse> handleInvalidPaymentMethod(InvalidPaymentMethodException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage());
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ErrorResponse> handleIdempotencyConflict(IdempotencyConflictException ex) {
        return buildResponse(HttpStatus.CONFLICT, "Conflict", ex.getMessage());
    }

    @ExceptionHandler(PaymentProcessingException.class)
    public ResponseEntity<ErrorResponse> handlePaymentProcessing(PaymentProcessingException ex) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, "Payment Failed", ex.getMessage());
    }

    @ExceptionHandler(GatewayBusinessException.class)
    public ResponseEntity<ErrorResponse> handleGatewayBusiness(GatewayBusinessException ex) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, "Gateway Error", ex.getMessage());
    }

    @ExceptionHandler(TemporaryGatewayException.class)
    public ResponseEntity<ErrorResponse> handleTemporaryGateway(TemporaryGatewayException ex) {
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, "Gateway Unavailable", ex.getMessage());
    }

    @ExceptionHandler(PaymentOrchestrationException.class)
    public ResponseEntity<ErrorResponse> handleOrchestration(PaymentOrchestrationException ex) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, "Orchestration Error", ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        return buildResponse(HttpStatus.BAD_REQUEST, "Validation Failed", message);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception ex) {
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error", ex.getMessage());
    }

    private ResponseEntity<ErrorResponse> buildResponse(HttpStatus status, String error, String message) {
        ErrorResponse body = ErrorResponse.builder()
                .status(status.value())
                .error(error)
                .message(message)
                .timestamp(System.currentTimeMillis())
                .build();
        return ResponseEntity.status(status).body(body);
    }
}
