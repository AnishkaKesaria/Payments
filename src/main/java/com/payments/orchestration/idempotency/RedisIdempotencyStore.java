package com.payments.orchestration.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.orchestration.config.IdempotencyProperties;
import com.payments.orchestration.dto.CreatePaymentResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Redis-backed idempotency store with atomic lock acquisition via SET NX.
 * Active when {@code payment.idempotency.store=redis}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "payment.idempotency.store", havingValue = "redis")
public class RedisIdempotencyStore implements IdempotencyStore {

    private static final String RESPONSE_KEY_PREFIX = "idempotency:response:";
    private static final String LOCK_KEY_PREFIX = "idempotency:lock:";
    private static final String LOCK_VALUE = "PROCESSING";

    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;
    private final IdempotencyProperties idempotencyProperties;

    @Override
    public Optional<CreatePaymentResponse> get(String idempotencyKey) {
        String cached = redisTemplate.opsForValue().get(responseKey(idempotencyKey));
        if (cached == null) {
            return Optional.empty();
        }
        try {
            CreatePaymentResponse response = objectMapper.readValue(cached, CreatePaymentResponse.class);
            log.info("Redis idempotency hit: key={} paymentId={}",
                    idempotencyKey, response.getPaymentId());
            return Optional.of(response);
        } catch (JsonProcessingException e) {
            log.warn("Failed to deserialize idempotency response: key={}", idempotencyKey, e);
            return Optional.empty();
        }
    }

    @Override
    public boolean tryAcquireProcessingLock(String idempotencyKey) {
        if (Boolean.TRUE.equals(redisTemplate.hasKey(responseKey(idempotencyKey)))) {
            return false;
        }

        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(
                lockKey(idempotencyKey),
                LOCK_VALUE,
                Duration.ofMinutes(idempotencyProperties.getProcessingLockTtlMinutes())
        );

        if (Boolean.TRUE.equals(acquired)) {
            log.info("Redis processing lock acquired: key={}", idempotencyKey);
            return true;
        }
        log.debug("Redis processing lock held by another request: key={}", idempotencyKey);
        return false;
    }

    @Override
    public void put(String idempotencyKey, CreatePaymentResponse response) {
        try {
            String json = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue().set(
                    responseKey(idempotencyKey),
                    json,
                    Duration.ofHours(idempotencyProperties.getTtlHours())
            );
            redisTemplate.delete(lockKey(idempotencyKey));
            log.info("Redis idempotency stored: key={} paymentId={} status={} ttlHours={}",
                    idempotencyKey, response.getPaymentId(), response.getStatus(),
                    idempotencyProperties.getTtlHours());
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize idempotency response: key={}", idempotencyKey, e);
            releaseProcessingLock(idempotencyKey);
        }
    }

    @Override
    public void releaseProcessingLock(String idempotencyKey) {
        redisTemplate.delete(lockKey(idempotencyKey));
        log.info("Redis processing lock released: key={}", idempotencyKey);
    }

    private String responseKey(String idempotencyKey) {
        return RESPONSE_KEY_PREFIX + idempotencyKey;
    }

    private String lockKey(String idempotencyKey) {
        return LOCK_KEY_PREFIX + idempotencyKey;
    }
}
