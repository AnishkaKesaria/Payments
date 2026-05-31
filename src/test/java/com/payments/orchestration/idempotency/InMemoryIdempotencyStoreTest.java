package com.payments.orchestration.idempotency;

import com.payments.orchestration.config.IdempotencyProperties;
import com.payments.orchestration.dto.CreatePaymentResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryIdempotencyStoreTest {

    private InMemoryIdempotencyStore store;

    @BeforeEach
    void setUp() {
        IdempotencyProperties properties = new IdempotencyProperties();
        store = new InMemoryIdempotencyStore(properties);
    }

    @Test
    void shouldStoreAndRetrievePaymentIdByKey() {
        CreatePaymentResponse response = CreatePaymentResponse.builder()
                .paymentId("PAY123")
                .status("SUCCESS")
                .gatewayUsed("GatewayA")
                .build();

        store.put("key-1", response);
        Optional<CreatePaymentResponse> result = store.get("key-1");

        assertTrue(result.isPresent());
        assertEquals("PAY123", result.get().getPaymentId());
    }

    @Test
    void shouldReturnEmptyForMissingKey() {
        assertTrue(store.get("unknown").isEmpty());
    }

    @Test
    void shouldAcquireLockOnlyOnce() {
        assertTrue(store.tryAcquireProcessingLock("lock-key"));
        assertFalse(store.tryAcquireProcessingLock("lock-key"));
    }

    @Test
    void shouldReleaseLockOnPutAndPreventReprocessing() {
        store.tryAcquireProcessingLock("lock-key");
        store.put("lock-key", CreatePaymentResponse.builder()
                .paymentId("PAY1")
                .status("SUCCESS")
                .gatewayUsed("GatewayA")
                .build());

        assertTrue(store.get("lock-key").isPresent());
        assertFalse(store.tryAcquireProcessingLock("lock-key"));
    }

    @Test
    void shouldPreventDuplicateLockWhenResponseExists() {
        store.put("key-1", CreatePaymentResponse.builder()
                .paymentId("PAY1")
                .status("SUCCESS")
                .gatewayUsed("GatewayA")
                .build());

        assertFalse(store.tryAcquireProcessingLock("key-1"));
    }

    @Test
    void shouldHandleConcurrentDuplicateRequests() throws Exception {
        AtomicInteger lockAcquiredCount = new AtomicInteger(0);
        AtomicReference<String> winnerPaymentId = new AtomicReference<>();
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(2);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        Runnable duplicateRequest = () -> {
            try {
                startLatch.await();
                if (store.tryAcquireProcessingLock("concurrent-key")) {
                    lockAcquiredCount.incrementAndGet();
                    Thread.sleep(50);
                    CreatePaymentResponse response = CreatePaymentResponse.builder()
                            .paymentId("PAY-WINNER")
                            .status("SUCCESS")
                            .gatewayUsed("GatewayA")
                            .build();
                    store.put("concurrent-key", response);
                    winnerPaymentId.set("PAY-WINNER");
                } else {
                    for (int i = 0; i < 20; i++) {
                        Optional<CreatePaymentResponse> cached = store.get("concurrent-key");
                        if (cached.isPresent()) {
                            winnerPaymentId.compareAndSet(null, cached.get().getPaymentId());
                            break;
                        }
                        Thread.sleep(10);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                doneLatch.countDown();
            }
        };

        executor.submit(duplicateRequest);
        executor.submit(duplicateRequest);
        startLatch.countDown();
        doneLatch.await(5, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(1, lockAcquiredCount.get());
        assertEquals("PAY-WINNER", store.get("concurrent-key").orElseThrow().getPaymentId());
    }
}
