package com.payments.orchestration.exception;

/**
 * Thrown when payment orchestration fails after all recovery attempts
 * (retries, failover) or when configuration is invalid.
 */
public class PaymentProcessingException extends PaymentOrchestrationException {

    public PaymentProcessingException(String message) {
        super(message);
    }

    public PaymentProcessingException(String message, Throwable cause) {
        super(message, cause);
    }
}
