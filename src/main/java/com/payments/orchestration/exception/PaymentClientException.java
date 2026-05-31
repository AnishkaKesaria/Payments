package com.payments.orchestration.exception;

/**
 * Base for client-facing errors (invalid input, resource not found).
 * Mapped to 4xx HTTP responses by {@link GlobalExceptionHandler}.
 */
public abstract class PaymentClientException extends PaymentOrchestrationException {

    protected PaymentClientException(String message) {
        super(message);
    }
}
