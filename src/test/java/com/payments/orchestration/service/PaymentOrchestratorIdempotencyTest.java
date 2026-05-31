package com.payments.orchestration.service;

import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.dto.CreatePaymentResponse;
import com.payments.orchestration.entity.PaymentMethod;
import com.payments.orchestration.idempotency.IdempotencyCheckResult;
import com.payments.orchestration.routing.RoutingEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentOrchestratorIdempotencyTest {

    @Mock
    private RoutingEngine routingEngine;

    @Mock
    private FailoverService failoverService;

    @Mock
    private PaymentPersistenceService paymentPersistenceService;

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private PaymentStatusTracker paymentStatusTracker;

    @InjectMocks
    private PaymentOrchestratorService paymentOrchestratorService;

    @Test
    void shouldReturnCachedResponseWithoutProcessing() {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .idempotencyKey("dup-key")
                .amount(1000L)
                .currency("INR")
                .paymentMethod(PaymentMethod.CARD)
                .build();
        CreatePaymentResponse cached = CreatePaymentResponse.builder()
                .paymentId("PAY-ORIGINAL")
                .status("SUCCESS")
                .gatewayUsed("GatewayA")
                .build();

        when(idempotencyService.checkBeforeProcessing("dup-key"))
                .thenReturn(IdempotencyCheckResult.cacheHit(cached));

        var result = paymentOrchestratorService.createPayment(request);

        assertEquals("PAY-ORIGINAL", result.getResponse().getPaymentId());
        assertTrue(result.isSuccessful());
        verify(paymentPersistenceService, never()).createPayment(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        verify(failoverService, never()).executeWithFailover(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldReturnConcurrentCompletedResponseWithoutProcessing() {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .idempotencyKey("concurrent-key")
                .amount(500L)
                .currency("INR")
                .paymentMethod(PaymentMethod.UPI)
                .build();
        CreatePaymentResponse completed = CreatePaymentResponse.builder()
                .paymentId("PAY-CONCURRENT")
                .status("SUCCESS")
                .gatewayUsed("GatewayB")
                .build();

        when(idempotencyService.checkBeforeProcessing("concurrent-key"))
                .thenReturn(IdempotencyCheckResult.concurrentCompleted(completed));

        var result = paymentOrchestratorService.createPayment(request);

        assertEquals("PAY-CONCURRENT", result.getResponse().getPaymentId());
        verify(paymentPersistenceService, never()).createPayment(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }
}
