package com.payments.orchestration.regression;

import com.payments.orchestration.config.PaymentRoutingProperties;
import com.payments.orchestration.config.RetryProperties;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentResponse;
import com.payments.orchestration.entity.PaymentMethod;
import com.payments.orchestration.exception.GatewayBusinessException;
import com.payments.orchestration.exception.InvalidPaymentMethodException;
import com.payments.orchestration.exception.PaymentProcessingException;
import com.payments.orchestration.exception.TemporaryGatewayException;
import com.payments.orchestration.gateway.PaymentGateway;
import com.payments.orchestration.idempotency.IdempotencyCheckResult;
import com.payments.orchestration.routing.ConfigurableRoutingStrategy;
import com.payments.orchestration.routing.RoutingEngine;
import com.payments.orchestration.service.FailoverService;
import com.payments.orchestration.service.GatewayExecutionService;
import com.payments.orchestration.service.IdempotencyService;
import com.payments.orchestration.support.PaymentTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression tests — verify previously fixed behaviour remains stable across releases.
 */
@ExtendWith(MockitoExtension.class)
@Tag("regression")
class PaymentRegressionTest {

    @Mock private PaymentGateway gatewayA;
    @Mock private PaymentGateway gatewayB;
    @Mock private com.payments.orchestration.gateway.PaymentGatewayFactory gatewayFactory;
    @Mock private GatewayExecutionService gatewayExecutionService;
    @Mock private com.payments.orchestration.repository.FailoverAttemptRepository failoverAttemptRepository;
    @Mock private IdempotencyService idempotencyService;
    @Mock private com.payments.orchestration.idempotency.IdempotencyStore idempotencyStore;

    private GatewayExecutionService realGatewayExecutionService;
    private FailoverService failoverService;
    private RoutingEngine routingEngine;

    @BeforeEach
    void setUp() {
        RetryProperties retryProperties = new RetryProperties();
        retryProperties.setMaxAttempts(3);
        retryProperties.setInitialDelayMs(1);
        retryProperties.setMultiplier(2.0);
        realGatewayExecutionService = new GatewayExecutionService(retryProperties);

        failoverService = new FailoverService(gatewayFactory, realGatewayExecutionService, failoverAttemptRepository);

        PaymentRoutingProperties routingProperties = new PaymentRoutingProperties();
        routingProperties.setRules(Map.of("CARD", "GatewayA", "UPI", "GatewayB"));
        routingEngine = new RoutingEngine(new ConfigurableRoutingStrategy(routingProperties));
    }

    @Test
    @DisplayName("TC-REG-001: CARD routes to GatewayA")
    void cardRoutesToGatewayA() {
        assertEquals("GatewayA", routingEngine.route(PaymentMethod.CARD));
    }

    @Test
    @DisplayName("TC-REG-002: UPI routes to GatewayB")
    void upiRoutesToGatewayB() {
        assertEquals("GatewayB", routingEngine.route(PaymentMethod.UPI));
    }

    @Test
    @DisplayName("TC-REG-003: Unsupported method throws InvalidPaymentMethodException")
    void unsupportedMethodRegression() {
        assertThrows(InvalidPaymentMethodException.class,
                () -> routingEngine.route(PaymentMethod.NET_BANKING));
    }

    @Test
    @DisplayName("TC-REG-004: Business failure is not retried")
    void businessFailureNotRetried() {
        GatewayPaymentRequest request = GatewayPaymentRequest.builder()
                .paymentId("PAY1").amount(100L).currency("INR").paymentMethod("CARD").build();
        when(gatewayA.getName()).thenReturn("GatewayA");
        when(gatewayA.process(request)).thenThrow(PaymentTestSupport.businessFailure("GatewayA"));

        assertThrows(GatewayBusinessException.class,
                () -> realGatewayExecutionService.execute(gatewayA, request));
        verify(gatewayA, times(1)).process(request);
    }

    @Test
    @DisplayName("TC-REG-005: Technical failure retried exactly 3 times")
    void technicalFailureRetriedThreeTimes() {
        GatewayPaymentRequest request = GatewayPaymentRequest.builder()
                .paymentId("PAY2").amount(100L).currency("INR").paymentMethod("CARD").build();
        when(gatewayA.getName()).thenReturn("GatewayA");
        when(gatewayA.process(request)).thenThrow(PaymentTestSupport.technicalFailure("GatewayA"));

        assertThrows(TemporaryGatewayException.class,
                () -> realGatewayExecutionService.execute(gatewayA, request));
        verify(gatewayA, times(3)).process(request);
    }

    @Test
    @DisplayName("TC-REG-006: Failover after primary retry exhaustion")
    void failoverAfterPrimaryExhaustion() {
        GatewayPaymentRequest request = GatewayPaymentRequest.builder()
                .paymentId("PAY3").amount(100L).currency("INR").paymentMethod("CARD").build();
        GatewayPaymentResponse success = PaymentTestSupport.successResponse("GatewayB", "PAY3");

        when(gatewayFactory.getGateway("GatewayA")).thenReturn(gatewayA);
        when(gatewayFactory.getGateway("GatewayB")).thenReturn(gatewayB);
        when(gatewayFactory.getFailoverGateway("GatewayA")).thenReturn("GatewayB");
        when(gatewayA.getName()).thenReturn("GatewayA");
        when(gatewayB.getName()).thenReturn("GatewayB");
        when(gatewayA.process(request)).thenThrow(PaymentTestSupport.technicalFailure("GatewayA"));
        when(gatewayB.process(request)).thenReturn(success);

        var result = failoverService.executeWithFailover("GatewayA", request);

        assertEquals("GatewayB", result.getProcessingGateway());
        verify(gatewayA, times(3)).process(request);
        verify(gatewayB, times(1)).process(request);
    }

    @Test
    @DisplayName("TC-REG-007: Both gateways exhausted throws PaymentProcessingException")
    void bothGatewaysExhausted() {
        GatewayPaymentRequest request = GatewayPaymentRequest.builder()
                .paymentId("PAY4").amount(100L).currency("INR").paymentMethod("CARD").build();

        when(gatewayFactory.getGateway("GatewayA")).thenReturn(gatewayA);
        when(gatewayFactory.getGateway("GatewayB")).thenReturn(gatewayB);
        when(gatewayFactory.getFailoverGateway("GatewayA")).thenReturn("GatewayB");
        when(gatewayA.getName()).thenReturn("GatewayA");
        when(gatewayB.getName()).thenReturn("GatewayB");
        when(gatewayA.process(request)).thenThrow(PaymentTestSupport.technicalFailure("GatewayA"));
        when(gatewayB.process(request)).thenThrow(PaymentTestSupport.technicalFailure("GatewayB"));

        assertThrows(PaymentProcessingException.class,
                () -> failoverService.executeWithFailover("GatewayA", request));
    }

    @Test
    @DisplayName("TC-REG-008: Duplicate idempotency key returns cached paymentId")
    void duplicateIdempotencyKeyRegression() {
        com.payments.orchestration.dto.CreatePaymentResponse cached =
                com.payments.orchestration.dto.CreatePaymentResponse.builder()
                        .paymentId("PAY-DUP").status("SUCCESS").gatewayUsed("GatewayA").build();

        IdempotencyService service = new IdempotencyService(idempotencyStore,
                new com.payments.orchestration.config.IdempotencyProperties());
        when(idempotencyStore.get("dup-reg")).thenReturn(Optional.of(cached));

        IdempotencyCheckResult result = service.checkBeforeProcessing("dup-reg");

        assertEquals(IdempotencyCheckResult.Status.CACHE_HIT, result.getStatus());
        assertEquals("PAY-DUP", result.getResponse().orElseThrow().getPaymentId());
    }
}
