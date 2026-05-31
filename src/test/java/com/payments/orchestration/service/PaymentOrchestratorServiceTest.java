package com.payments.orchestration.service;

import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.dto.CreatePaymentResponse;
import com.payments.orchestration.dto.FailoverExecutionResult;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentResponse;
import com.payments.orchestration.entity.Payment;
import com.payments.orchestration.entity.PaymentMethod;
import com.payments.orchestration.entity.PaymentStatus;
import com.payments.orchestration.exception.PaymentNotFoundException;
import com.payments.orchestration.idempotency.IdempotencyCheckResult;
import com.payments.orchestration.routing.RoutingEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentOrchestratorServiceTest {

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

    private CreatePaymentRequest request;

    @BeforeEach
    void setUp() {
        request = CreatePaymentRequest.builder()
                .idempotencyKey("abc123")
                .amount(1000L)
                .currency("INR")
                .paymentMethod(PaymentMethod.CARD)
                .build();
    }

    @Test
    void shouldReturnCachedIdempotentResponse() {
        CreatePaymentResponse cached = CreatePaymentResponse.builder()
                .paymentId("PAY123")
                .status("SUCCESS")
                .gatewayUsed("GatewayA")
                .build();
        when(idempotencyService.checkBeforeProcessing("abc123"))
                .thenReturn(IdempotencyCheckResult.cacheHit(cached));

        var result = paymentOrchestratorService.createPayment(request);

        assertEquals("PAY123", result.getResponse().getPaymentId());
        assertEquals(true, result.isSuccessful());
        verify(paymentPersistenceService, never()).createPayment(any(), any());
    }

    @Test
    void shouldProcessNewPaymentSuccessfully() {
        Payment payment = Payment.builder()
                .paymentId("PAY123")
                .status(PaymentStatus.INITIATED)
                .build();
        GatewayPaymentResponse gatewayResponse = GatewayPaymentResponse.builder()
                .paymentId("PAY123")
                .success(true)
                .gatewayName("GatewayA")
                .build();

        when(idempotencyService.checkBeforeProcessing("abc123"))
                .thenReturn(IdempotencyCheckResult.lockAcquired());
        when(paymentPersistenceService.findByIdempotencyKey("abc123")).thenReturn(Optional.empty());
        when(paymentPersistenceService.createPayment(eq(request), any())).thenReturn(payment);
        when(paymentPersistenceService.updateStatus(payment, PaymentStatus.PROCESSING)).thenReturn(payment);
        when(routingEngine.route(PaymentMethod.CARD)).thenReturn("GatewayA");
        when(failoverService.executeWithFailover(eq("GatewayA"), any(GatewayPaymentRequest.class)))
                .thenReturn(FailoverExecutionResult.builder()
                        .response(gatewayResponse)
                        .primaryGateway("GatewayA")
                        .processingGateway("GatewayA")
                        .failedOver(false)
                        .build());
        when(paymentPersistenceService.markSuccess(payment, "GatewayA")).thenReturn(payment);

        var result = paymentOrchestratorService.createPayment(request);

        assertEquals("SUCCESS", result.getResponse().getStatus());
        assertEquals("GatewayA", result.getResponse().getGatewayUsed());
        verify(idempotencyService).storeResponse(eq("abc123"), any(CreatePaymentResponse.class));
        verify(paymentStatusTracker).recordTransition(any(), eq(PaymentStatus.INITIATED));
        verify(paymentStatusTracker).recordTransition(any(), eq(PaymentStatus.PROCESSING));
        verify(paymentStatusTracker).recordTransition(any(), eq(PaymentStatus.SUCCESS));
    }

    @Test
    void shouldReturnExistingPaymentForDuplicateIdempotencyKeyInDb() {
        Payment existing = Payment.builder()
                .paymentId("PAY999")
                .status(PaymentStatus.SUCCESS)
                .gatewayUsed("GatewayA")
                .build();

        when(idempotencyService.checkBeforeProcessing("abc123"))
                .thenReturn(IdempotencyCheckResult.lockAcquired());
        when(paymentPersistenceService.findByIdempotencyKey("abc123")).thenReturn(Optional.of(existing));

        var result = paymentOrchestratorService.createPayment(request);

        assertEquals("PAY999", result.getResponse().getPaymentId());
        verify(idempotencyService).storeResponse(eq("abc123"), any(CreatePaymentResponse.class));
        verify(paymentPersistenceService, never()).createPayment(any(), any());
    }

    @Test
    void shouldThrowWhenPaymentNotFound() {
        when(paymentPersistenceService.findByPaymentId("UNKNOWN")).thenReturn(Optional.empty());

        assertThrows(PaymentNotFoundException.class,
                () -> paymentOrchestratorService.getPayment("UNKNOWN"));
    }

    @Test
    void shouldReturnPaymentDetails() {
        Payment payment = Payment.builder()
                .paymentId("PAY123")
                .amount(1000L)
                .status(PaymentStatus.SUCCESS)
                .build();
        when(paymentPersistenceService.findByPaymentId("PAY123")).thenReturn(Optional.of(payment));

        var result = paymentOrchestratorService.getPayment("PAY123");

        assertEquals(1000L, result.getAmount());
        assertEquals("SUCCESS", result.getStatus());
    }
}
