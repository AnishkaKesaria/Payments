package com.payments.orchestration.exception;

/**
 * Base for errors originating from payment gateway providers.
 * Subtypes distinguish retryable transient failures from permanent business declines.
 */
public abstract class PaymentGatewayException extends PaymentOrchestrationException {

    protected PaymentGatewayException(String message) {
        super(message);
    }

    protected PaymentGatewayException(String message, Throwable cause) {
        super(message, cause);
    }
}
