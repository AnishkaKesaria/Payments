package com.payments.orchestration.service;

import com.payments.orchestration.dto.FailoverExecutionResult;
import com.payments.orchestration.dto.GatewayExecutionResult;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentResponse;
import com.payments.orchestration.exception.GatewayBusinessException;
import com.payments.orchestration.exception.TemporaryGatewayException;
import com.payments.orchestration.gateway.PaymentGateway;
import com.payments.orchestration.gateway.PaymentGatewayFactory;
import com.payments.orchestration.repository.FailoverAttemptRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FailoverServiceTest {

    @Mock
    private PaymentGatewayFactory gatewayFactory;

    @Mock
    private GatewayExecutionService gatewayExecutionService;

    @Mock
    private FailoverAttemptRepository failoverAttemptRepository;

    @Mock
    private PaymentGateway gatewayA;

    @Mock
    private PaymentGateway gatewayB;

    @InjectMocks
    private FailoverService failoverService;

    private GatewayPaymentRequest request;

    @BeforeEach
    void setUp() {
        request = GatewayPaymentRequest.builder()
                .paymentId("PAY123")
                .amount(1000L)
                .currency("INR")
                .paymentMethod("CARD")
                .build();
    }

    @Test
    void shouldReturnPrimaryGatewayResponseOnSuccess() {
        GatewayPaymentResponse response = GatewayPaymentResponse.builder()
                .paymentId("PAY123")
                .success(true)
                .gatewayName("GatewayA")
                .build();

        when(gatewayFactory.getGateway("GatewayA")).thenReturn(gatewayA);
        when(gatewayExecutionService.execute(gatewayA, request))
                .thenReturn(GatewayExecutionResult.builder()
                        .response(response)
                        .gatewayName("GatewayA")
                        .attemptsUsed(1)
                        .succeededOnRetry(false)
                        .build());

        FailoverExecutionResult result = failoverService.executeWithFailover("GatewayA", request);

        assertEquals("GatewayA", result.getProcessingGateway());
        assertFalse(result.isFailedOver());
        verify(failoverAttemptRepository, never()).save(any());
    }

    @Test
    void shouldFailoverAfterPrimaryRetriesExhausted() {
        GatewayPaymentResponse failoverResponse = GatewayPaymentResponse.builder()
                .paymentId("PAY123")
                .success(true)
                .gatewayName("GatewayB")
                .build();

        when(gatewayFactory.getGateway("GatewayA")).thenReturn(gatewayA);
        when(gatewayFactory.getGateway("GatewayB")).thenReturn(gatewayB);
        when(gatewayFactory.getFailoverGateway("GatewayA")).thenReturn("GatewayB");
        when(gatewayExecutionService.execute(gatewayA, request))
                .thenThrow(new TemporaryGatewayException("GatewayA", "GatewayA down"));
        when(gatewayExecutionService.execute(gatewayB, request))
                .thenReturn(GatewayExecutionResult.builder()
                        .response(failoverResponse)
                        .gatewayName("GatewayB")
                        .attemptsUsed(1)
                        .succeededOnRetry(false)
                        .build());

        FailoverExecutionResult result = failoverService.executeWithFailover("GatewayA", request);

        assertEquals("GatewayB", result.getProcessingGateway());
        assertTrue(result.isFailedOver());
        verify(failoverAttemptRepository).save(any());
    }

    @Test
    void shouldFailoverFromGatewayBToGatewayA() {
        GatewayPaymentResponse failoverResponse = GatewayPaymentResponse.builder()
                .paymentId("PAY123")
                .success(true)
                .gatewayName("GatewayA")
                .build();

        when(gatewayFactory.getGateway("GatewayB")).thenReturn(gatewayB);
        when(gatewayFactory.getGateway("GatewayA")).thenReturn(gatewayA);
        when(gatewayFactory.getFailoverGateway("GatewayB")).thenReturn("GatewayA");
        when(gatewayExecutionService.execute(gatewayB, request))
                .thenThrow(new TemporaryGatewayException("GatewayB", "GatewayB down"));
        when(gatewayExecutionService.execute(gatewayA, request))
                .thenReturn(GatewayExecutionResult.builder()
                        .response(failoverResponse)
                        .gatewayName("GatewayA")
                        .attemptsUsed(2)
                        .succeededOnRetry(true)
                        .build());

        FailoverExecutionResult result = failoverService.executeWithFailover("GatewayB", request);

        assertEquals("GatewayA", result.getProcessingGateway());
        assertTrue(result.isFailedOver());
    }

    @Test
    void shouldNotFailoverOnBusinessFailure() {
        when(gatewayFactory.getGateway("GatewayA")).thenReturn(gatewayA);
        when(gatewayExecutionService.execute(gatewayA, request))
                .thenThrow(new GatewayBusinessException("GatewayA", "Declined"));

        assertThrows(GatewayBusinessException.class,
                () -> failoverService.executeWithFailover("GatewayA", request));
        verify(failoverAttemptRepository, never()).save(any());
    }

    @Test
    void shouldPersistFailoverAttemptOnSuccess() {
        GatewayPaymentResponse failoverResponse = GatewayPaymentResponse.builder()
                .paymentId("PAY123")
                .success(true)
                .gatewayName("GatewayB")
                .build();

        when(gatewayFactory.getGateway("GatewayA")).thenReturn(gatewayA);
        when(gatewayFactory.getGateway("GatewayB")).thenReturn(gatewayB);
        when(gatewayFactory.getFailoverGateway("GatewayA")).thenReturn("GatewayB");
        when(gatewayExecutionService.execute(gatewayA, request))
                .thenThrow(new TemporaryGatewayException("GatewayA", "timeout"));
        when(gatewayExecutionService.execute(gatewayB, request))
                .thenReturn(GatewayExecutionResult.builder()
                        .response(failoverResponse)
                        .gatewayName("GatewayB")
                        .attemptsUsed(1)
                        .succeededOnRetry(false)
                        .build());

        failoverService.executeWithFailover("GatewayA", request);

        ArgumentCaptor<com.payments.orchestration.entity.FailoverAttempt> captor =
                ArgumentCaptor.forClass(com.payments.orchestration.entity.FailoverAttempt.class);
        verify(failoverAttemptRepository).save(captor.capture());
        assertEquals("GatewayA", captor.getValue().getPrimaryGateway());
        assertEquals("GatewayB", captor.getValue().getFailoverGateway());
        assertEquals(true, captor.getValue().isSuccess());
    }
}
