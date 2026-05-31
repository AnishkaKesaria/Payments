package com.payments.orchestration.idempotency;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.orchestration.config.IdempotencyProperties;
import com.payments.orchestration.dto.CreatePaymentResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisIdempotencyStoreTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private RedisIdempotencyStore store;

    @BeforeEach
    void setUp() {
        IdempotencyProperties properties = new IdempotencyProperties();
        properties.setTtlHours(24);
        properties.setProcessingLockTtlMinutes(5);
        store = new RedisIdempotencyStore(redisTemplate, new ObjectMapper(), properties);
    }

    @Test
    void shouldRetrieveStoredPaymentId() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        CreatePaymentResponse response = CreatePaymentResponse.builder()
                .paymentId("PAY123")
                .status("SUCCESS")
                .gatewayUsed("GatewayA")
                .build();
        String json = new ObjectMapper().writeValueAsString(response);
        when(valueOperations.get("idempotency:response:abc123")).thenReturn(json);

        Optional<CreatePaymentResponse> result = store.get("abc123");

        assertTrue(result.isPresent());
        assertEquals("PAY123", result.get().getPaymentId());
    }

    @Test
    void shouldAcquireLockWithSetIfAbsent() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.hasKey("idempotency:response:new-key")).thenReturn(false);
        when(valueOperations.setIfAbsent(
                eq("idempotency:lock:new-key"),
                eq("PROCESSING"),
                any(Duration.class)
        )).thenReturn(true);

        assertTrue(store.tryAcquireProcessingLock("new-key"));
    }

    @Test
    void shouldNotAcquireLockWhenResponseExists() {
        when(redisTemplate.hasKey("idempotency:response:existing")).thenReturn(true);

        assertFalse(store.tryAcquireProcessingLock("existing"));
        verify(valueOperations, never()).setIfAbsent(any(), any(), any(Duration.class));
    }

    @Test
    void shouldStoreResponseWithTtlAndReleaseLock() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        CreatePaymentResponse response = CreatePaymentResponse.builder()
                .paymentId("PAY456")
                .status("SUCCESS")
                .gatewayUsed("GatewayB")
                .build();

        store.put("key-1", response);

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(
                eq("idempotency:response:key-1"),
                jsonCaptor.capture(),
                eq(Duration.ofHours(24))
        );
        CreatePaymentResponse stored = new ObjectMapper().readValue(jsonCaptor.getValue(), CreatePaymentResponse.class);
        assertEquals("PAY456", stored.getPaymentId());
        verify(redisTemplate).delete("idempotency:lock:key-1");
    }

    @Test
    void shouldReleaseLockWithoutStoringResponse() {
        store.releaseProcessingLock("key-1");
        verify(redisTemplate).delete("idempotency:lock:key-1");
    }
}
