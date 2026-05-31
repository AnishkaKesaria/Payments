package com.payments.orchestration.service;

import com.payments.orchestration.config.RetryProperties;
import com.payments.orchestration.dto.GatewayExecutionResult;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentResponse;
import com.payments.orchestration.exception.GatewayBusinessException;
import com.payments.orchestration.exception.TemporaryGatewayException;
import com.payments.orchestration.gateway.PaymentGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GatewayExecutionServiceRetryTest {

    @Mock
    private PaymentGateway paymentGateway;

    private GatewayExecutionService gatewayExecutionService;

    @BeforeEach
    void setUp() {
        RetryProperties retryProperties = new RetryProperties();
        retryProperties.setMaxAttempts(3);
        retryProperties.setInitialDelayMs(1);
        retryProperties.setMultiplier(2.0);
        gatewayExecutionService = new GatewayExecutionService(retryProperties);
    }

    @Test
    void shouldRetryOnTechnicalFailureAndEventuallySucceed() {
        GatewayPaymentRequest request = buildRequest();
        GatewayPaymentResponse successResponse = GatewayPaymentResponse.builder()
                .paymentId("PAY123")
                .success(true)
                .gatewayName("GatewayA")
                .build();

        when(paymentGateway.getName()).thenReturn("GatewayA");
        when(paymentGateway.process(request))
                .thenThrow(new TemporaryGatewayException("GatewayA", "timeout"))
                .thenThrow(new TemporaryGatewayException("GatewayA", "timeout"))
                .thenReturn(successResponse);

        GatewayExecutionResult result = gatewayExecutionService.execute(paymentGateway, request);

        assertEquals("GatewayA", result.getGatewayName());
        assertEquals(3, result.getAttemptsUsed());
        assertTrue(result.isSucceededOnRetry());
        verify(paymentGateway, times(3)).process(request);
    }

    @Test
    void shouldNotRetryOnBusinessFailure() {
        GatewayPaymentRequest request = buildRequest();

        when(paymentGateway.getName()).thenReturn("GatewayA");
        when(paymentGateway.process(request))
                .thenThrow(new GatewayBusinessException("GatewayA", "declined"));

        assertThrows(GatewayBusinessException.class,
                () -> gatewayExecutionService.execute(paymentGateway, request));
        verify(paymentGateway, times(1)).process(request);
    }

    @Test
    void shouldExhaustRetriesAndThrowTechnicalException() {
        GatewayPaymentRequest request = buildRequest();

        when(paymentGateway.getName()).thenReturn("GatewayA");
        when(paymentGateway.process(request))
                .thenThrow(new TemporaryGatewayException("GatewayA", "persistent failure"));

        assertThrows(TemporaryGatewayException.class,
                () -> gatewayExecutionService.execute(paymentGateway, request));
        verify(paymentGateway, times(3)).process(request);
    }

    private GatewayPaymentRequest buildRequest() {
        return GatewayPaymentRequest.builder()
                .paymentId("PAY123")
                .amount(1000L)
                .currency("INR")
                .paymentMethod("CARD")
                .build();
    }
}
