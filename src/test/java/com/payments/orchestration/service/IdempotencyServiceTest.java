package com.payments.orchestration.service;

import com.payments.orchestration.config.IdempotencyProperties;
import com.payments.orchestration.dto.CreatePaymentResponse;
import com.payments.orchestration.exception.IdempotencyConflictException;
import com.payments.orchestration.idempotency.IdempotencyCheckResult;
import com.payments.orchestration.idempotency.IdempotencyStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    @Mock
    private IdempotencyStore idempotencyStore;

    private IdempotencyService idempotencyService;

    @BeforeEach
    void setUp() {
        IdempotencyProperties properties = new IdempotencyProperties();
        properties.setWaitMaxAttempts(3);
        properties.setWaitIntervalMs(1);
        idempotencyService = new IdempotencyService(idempotencyStore, properties);
    }

    @Test
    void shouldReturnCacheHitBeforeProcessing() {
        CreatePaymentResponse cached = CreatePaymentResponse.builder()
                .paymentId("PAY123")
                .status("SUCCESS")
                .gatewayUsed("GatewayA")
                .build();
        when(idempotencyStore.get("abc123")).thenReturn(Optional.of(cached));

        IdempotencyCheckResult result = idempotencyService.checkBeforeProcessing("abc123");

        assertEquals(IdempotencyCheckResult.Status.CACHE_HIT, result.getStatus());
        assertEquals("PAY123", result.getResponse().orElseThrow().getPaymentId());
        verify(idempotencyStore, never()).tryAcquireProcessingLock("abc123");
    }

    @Test
    void shouldAcquireLockWhenNoCachedResponse() {
        when(idempotencyStore.get("new-key")).thenReturn(Optional.empty());
        when(idempotencyStore.tryAcquireProcessingLock("new-key")).thenReturn(true);

        IdempotencyCheckResult result = idempotencyService.checkBeforeProcessing("new-key");

        assertEquals(IdempotencyCheckResult.Status.LOCK_ACQUIRED, result.getStatus());
        assertTrue(result.shouldProcess());
    }

    @Test
    void shouldReturnCacheHitOnDoubleCheckAfterLock() {
        CreatePaymentResponse cached = CreatePaymentResponse.builder()
                .paymentId("PAY999")
                .status("SUCCESS")
                .gatewayUsed("GatewayB")
                .build();
        when(idempotencyStore.get("race-key"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(cached));
        when(idempotencyStore.tryAcquireProcessingLock("race-key")).thenReturn(true);

        IdempotencyCheckResult result = idempotencyService.checkBeforeProcessing("race-key");

        assertEquals(IdempotencyCheckResult.Status.CACHE_HIT, result.getStatus());
        verify(idempotencyStore).releaseProcessingLock("race-key");
    }

    @Test
    void shouldWaitForConcurrentRequestToComplete() {
        CreatePaymentResponse completed = CreatePaymentResponse.builder()
                .paymentId("PAY456")
                .status("SUCCESS")
                .gatewayUsed("GatewayA")
                .build();
        when(idempotencyStore.get("concurrent-key"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(completed));
        when(idempotencyStore.tryAcquireProcessingLock("concurrent-key")).thenReturn(false);

        IdempotencyCheckResult result = idempotencyService.checkBeforeProcessing("concurrent-key");

        assertEquals(IdempotencyCheckResult.Status.CONCURRENT_COMPLETED, result.getStatus());
        assertEquals("PAY456", result.getResponse().orElseThrow().getPaymentId());
    }

    @Test
    void shouldThrowConflictWhenConcurrentRequestTimesOut() {
        when(idempotencyStore.get("timeout-key")).thenReturn(Optional.empty());
        when(idempotencyStore.tryAcquireProcessingLock("timeout-key")).thenReturn(false);

        assertThrows(IdempotencyConflictException.class,
                () -> idempotencyService.checkBeforeProcessing("timeout-key"));
    }

    @Test
    void shouldStoreResponseWithPaymentId() {
        CreatePaymentResponse response = CreatePaymentResponse.builder()
                .paymentId("PAY789")
                .status("SUCCESS")
                .gatewayUsed("GatewayA")
                .build();

        idempotencyService.storeResponse("key-1", response);

        verify(idempotencyStore).put("key-1", response);
    }

    @Test
    void shouldReleaseProcessingLock() {
        idempotencyService.releaseProcessingLock("key-1");
        verify(idempotencyStore).releaseProcessingLock("key-1");
    }
}
