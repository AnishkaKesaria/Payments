package com.payments.orchestration.idempotency;

import com.payments.orchestration.config.IdempotencyProperties;
import com.payments.orchestration.dto.CreatePaymentResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory idempotency store for local development.
 * Uses {@link ConcurrentHashMap#putIfAbsent} for atomic lock acquisition.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "payment.idempotency.store", havingValue = "memory", matchIfMissing = true)
public class InMemoryIdempotencyStore implements IdempotencyStore {

    private static final Object LOCK_PLACEHOLDER = new Object();

    private final Map<String, CreatePaymentResponse> responses = new ConcurrentHashMap<>();
    private final Map<String, Object> processingLocks = new ConcurrentHashMap<>();

    private final IdempotencyProperties idempotencyProperties;

    public InMemoryIdempotencyStore(IdempotencyProperties idempotencyProperties) {
        this.idempotencyProperties = idempotencyProperties;
    }

    @Override
    public Optional<CreatePaymentResponse> get(String idempotencyKey) {
        CreatePaymentResponse response = responses.get(idempotencyKey);
        if (response != null) {
            log.info("In-memory idempotency hit: key={} paymentId={}",
                    idempotencyKey, response.getPaymentId());
        }
        return Optional.ofNullable(response);
    }

    @Override
    public boolean tryAcquireProcessingLock(String idempotencyKey) {
        if (responses.containsKey(idempotencyKey)) {
            return false;
        }
        Object existing = processingLocks.putIfAbsent(idempotencyKey, LOCK_PLACEHOLDER);
        if (existing == null) {
            log.info("In-memory processing lock acquired: key={}", idempotencyKey);
            return true;
        }
        log.debug("In-memory processing lock held by another request: key={}", idempotencyKey);
        return false;
    }

    @Override
    public void put(String idempotencyKey, CreatePaymentResponse response) {
        responses.put(idempotencyKey, response);
        processingLocks.remove(idempotencyKey);
        log.info("In-memory idempotency stored: key={} paymentId={} status={}",
                idempotencyKey, response.getPaymentId(), response.getStatus());
    }

    @Override
    public void releaseProcessingLock(String idempotencyKey) {
        processingLocks.remove(idempotencyKey);
        log.info("In-memory processing lock released: key={}", idempotencyKey);
    }
}
