package com.payments.orchestration.service;

import com.payments.orchestration.config.IdempotencyProperties;
import com.payments.orchestration.dto.CreatePaymentResponse;
import com.payments.orchestration.exception.IdempotencyConflictException;
import com.payments.orchestration.idempotency.IdempotencyCheckResult;
import com.payments.orchestration.idempotency.IdempotencyStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Idempotency service — prevents duplicate charges by caching payment responses per idempotency key.
 * <p>
 * Lookup always occurs before payment processing. Concurrent duplicate requests are handled via
 * atomic processing locks and poll-and-wait for the in-flight request to complete.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final IdempotencyStore idempotencyStore;
    private final IdempotencyProperties idempotencyProperties;

    /**
     * Performs idempotency check before any payment processing.
     * <ol>
     *   <li>Return cached response if key was previously processed (cache hit).</li>
     *   <li>Acquire processing lock atomically (first request wins).</li>
     *   <li>If lock held by another request, poll until response is available.</li>
     * </ol>
     */
    public IdempotencyCheckResult checkBeforeProcessing(String idempotencyKey) {
        Optional<CreatePaymentResponse> cached = idempotencyStore.get(idempotencyKey);
        if (cached.isPresent()) {
            log.info("Idempotency cache hit before processing: key={} paymentId={}",
                    idempotencyKey, cached.get().getPaymentId());
            return IdempotencyCheckResult.cacheHit(cached.get());
        }

        if (idempotencyStore.tryAcquireProcessingLock(idempotencyKey)) {
            cached = idempotencyStore.get(idempotencyKey);
            if (cached.isPresent()) {
                idempotencyStore.releaseProcessingLock(idempotencyKey);
                log.info("Idempotency cache hit after lock (double-check): key={} paymentId={}",
                        idempotencyKey, cached.get().getPaymentId());
                return IdempotencyCheckResult.cacheHit(cached.get());
            }
            log.info("Idempotency lock acquired — proceeding with processing: key={}", idempotencyKey);
            return IdempotencyCheckResult.lockAcquired();
        }

        log.info("Concurrent duplicate detected — waiting for in-flight request: key={}", idempotencyKey);
        return waitForConcurrentCompletion(idempotencyKey);
    }

    /**
     * Stores the payment response (including paymentId) against the idempotency key and releases the lock.
     */
    public void storeResponse(String idempotencyKey, CreatePaymentResponse response) {
        idempotencyStore.put(idempotencyKey, response);
        log.info("Idempotency record stored: key={} paymentId={} status={}",
                idempotencyKey, response.getPaymentId(), response.getStatus());
    }

    /**
     * Releases the processing lock when payment processing fails before a response can be stored.
     */
    public void releaseProcessingLock(String idempotencyKey) {
        idempotencyStore.releaseProcessingLock(idempotencyKey);
    }

    private IdempotencyCheckResult waitForConcurrentCompletion(String idempotencyKey) {
        for (int attempt = 1; attempt <= idempotencyProperties.getWaitMaxAttempts(); attempt++) {
            Optional<CreatePaymentResponse> cached = idempotencyStore.get(idempotencyKey);
            if (cached.isPresent()) {
                log.info("Concurrent request completed: key={} paymentId={} waitAttempt={}",
                        idempotencyKey, cached.get().getPaymentId(), attempt);
                return IdempotencyCheckResult.concurrentCompleted(cached.get());
            }
            sleep(idempotencyProperties.getWaitIntervalMs());
        }
        throw new IdempotencyConflictException(idempotencyKey);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IdempotencyConflictException("interrupted");
        }
    }
}
