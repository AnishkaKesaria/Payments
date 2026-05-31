package com.payments.orchestration.idempotency;

import com.payments.orchestration.dto.CreatePaymentResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Optional;

/**
 * Result of an idempotency check performed before payment processing.
 */
@Getter
@RequiredArgsConstructor
public class IdempotencyCheckResult {

    public enum Status {
        /** A completed response was found — return immediately without processing. */
        CACHE_HIT,
        /** This request acquired the lock — proceed with payment processing. */
        LOCK_ACQUIRED,
        /** A concurrent request completed while waiting — return its response. */
        CONCURRENT_COMPLETED
    }

    private final Status status;
    private final CreatePaymentResponse response;

    public static IdempotencyCheckResult cacheHit(CreatePaymentResponse response) {
        return new IdempotencyCheckResult(Status.CACHE_HIT, response);
    }

    public static IdempotencyCheckResult lockAcquired() {
        return new IdempotencyCheckResult(Status.LOCK_ACQUIRED, null);
    }

    public static IdempotencyCheckResult concurrentCompleted(CreatePaymentResponse response) {
        return new IdempotencyCheckResult(Status.CONCURRENT_COMPLETED, response);
    }

    public Optional<CreatePaymentResponse> getResponse() {
        return Optional.ofNullable(response);
    }

    public boolean shouldProcess() {
        return status == Status.LOCK_ACQUIRED;
    }
}
