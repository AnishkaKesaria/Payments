package com.payments.orchestration.exception;

/**
 * Root exception for all payment orchestration domain errors.
 * Enables unified handling and a clear separation from generic runtime failures.
 */
public abstract class PaymentOrchestrationException extends RuntimeException {

    protected PaymentOrchestrationException(String message) {
        super(message);
    }

    protected PaymentOrchestrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
