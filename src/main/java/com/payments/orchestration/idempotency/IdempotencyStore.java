package com.payments.orchestration.idempotency;

import com.payments.orchestration.dto.CreatePaymentResponse;

import java.util.Optional;

/**
 * Storage abstraction for idempotency records and processing locks.
 * Implementations must support atomic lock acquisition to prevent duplicate processing.
 */
public interface IdempotencyStore {

    /**
     * Retrieves a cached payment response for the idempotency key, if one exists.
     */
    Optional<CreatePaymentResponse> get(String idempotencyKey);

    /**
     * Atomically acquires a processing lock for the idempotency key.
     *
     * @return {@code true} if the lock was acquired, {@code false} if another request holds it
     */
    boolean tryAcquireProcessingLock(String idempotencyKey);

    /**
     * Stores the payment response (including paymentId) and releases the processing lock.
     */
    void put(String idempotencyKey, CreatePaymentResponse response);

    /**
     * Releases the processing lock without storing a response (e.g. on unrecoverable failure).
     */
    void releaseProcessingLock(String idempotencyKey);
}
