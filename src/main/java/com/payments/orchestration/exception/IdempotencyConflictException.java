package com.payments.orchestration.exception;

/**
 * Thrown when a duplicate request arrives while the original is still processing
 * and the wait timeout expires before a cached response becomes available.
 */
public class IdempotencyConflictException extends PaymentClientException {

    public IdempotencyConflictException(String idempotencyKey) {
        super("Duplicate request for idempotency key '" + idempotencyKey
                + "' is still being processed. Retry shortly.");
    }
}
