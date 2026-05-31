package com.payments.orchestration.sanity;

import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.dto.CreatePaymentResponse;
import com.payments.orchestration.dto.CreatePaymentResult;
import com.payments.orchestration.dto.FailoverExecutionResult;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentResponse;
import com.payments.orchestration.entity.PaymentMethod;
import com.payments.orchestration.entity.PaymentStatus;
import com.payments.orchestration.idempotency.IdempotencyCheckResult;
import com.payments.orchestration.routing.RoutingEngine;
import com.payments.orchestration.service.PaymentOrchestratorService;
import com.payments.orchestration.service.PaymentPersistenceService;
import com.payments.orchestration.service.FailoverService;
import com.payments.orchestration.service.IdempotencyService;
import com.payments.orchestration.service.PaymentStatusTracker;
import com.payments.orchestration.support.PaymentTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Sanity tests — minimal critical-path checks run before deeper regression suites.
 */
@ExtendWith(MockitoExtension.class)
@Tag("sanity")
class PaymentSanityTest {

    @Mock private RoutingEngine routingEngine;
    @Mock private FailoverService failoverService;
    @Mock private PaymentPersistenceService paymentPersistenceService;
    @Mock private IdempotencyService idempotencyService;
    @Mock private PaymentStatusTracker paymentStatusTracker;

    @InjectMocks
    private PaymentOrchestratorService paymentOrchestratorService;

    @Test
    @DisplayName("TC-SAN-001: CARD payment routes to GatewayA and succeeds")
    void cardPaymentSanity() {
        CreatePaymentRequest request = PaymentTestSupport.cardPaymentRequest("san-card");
        var payment = com.payments.orchestration.entity.Payment.builder()
                .paymentId("PAY-SAN-1").status(PaymentStatus.INITIATED).build();
        GatewayPaymentResponse gwResponse = PaymentTestSupport.successResponse("GatewayA", "PAY-SAN-1");

        when(idempotencyService.checkBeforeProcessing("san-card"))
                .thenReturn(IdempotencyCheckResult.lockAcquired());
        when(paymentPersistenceService.findByIdempotencyKey("san-card")).thenReturn(Optional.empty());
        when(paymentPersistenceService.createPayment(eq(request), any())).thenReturn(payment);
        when(paymentPersistenceService.updateStatus(payment, PaymentStatus.PROCESSING)).thenReturn(payment);
        when(routingEngine.route(PaymentMethod.CARD)).thenReturn("GatewayA");
        when(failoverService.executeWithFailover(eq("GatewayA"), any(GatewayPaymentRequest.class)))
                .thenReturn(FailoverExecutionResult.builder()
                        .response(gwResponse).primaryGateway("GatewayA")
                        .processingGateway("GatewayA").failedOver(false).build());
        when(paymentPersistenceService.markSuccess(payment, "GatewayA")).thenReturn(payment);

        CreatePaymentResult result = paymentOrchestratorService.createPayment(request);

        assertTrue(result.isSuccessful());
        assertEquals("GatewayA", result.getResponse().getGatewayUsed());
    }

    @Test
    @DisplayName("TC-SAN-002: UPI payment routes to GatewayB and succeeds")
    void upiPaymentSanity() {
        CreatePaymentRequest request = PaymentTestSupport.upiPaymentRequest("san-upi");
        var payment = com.payments.orchestration.entity.Payment.builder()
                .paymentId("PAY-SAN-2").status(PaymentStatus.INITIATED).build();
        GatewayPaymentResponse gwResponse = PaymentTestSupport.successResponse("GatewayB", "PAY-SAN-2");

        when(idempotencyService.checkBeforeProcessing("san-upi"))
                .thenReturn(IdempotencyCheckResult.lockAcquired());
        when(paymentPersistenceService.findByIdempotencyKey("san-upi")).thenReturn(Optional.empty());
        when(paymentPersistenceService.createPayment(eq(request), any())).thenReturn(payment);
        when(paymentPersistenceService.updateStatus(payment, PaymentStatus.PROCESSING)).thenReturn(payment);
        when(routingEngine.route(PaymentMethod.UPI)).thenReturn("GatewayB");
        when(failoverService.executeWithFailover(eq("GatewayB"), any(GatewayPaymentRequest.class)))
                .thenReturn(FailoverExecutionResult.builder()
                        .response(gwResponse).primaryGateway("GatewayB")
                        .processingGateway("GatewayB").failedOver(false).build());
        when(paymentPersistenceService.markSuccess(payment, "GatewayB")).thenReturn(payment);

        CreatePaymentResult result = paymentOrchestratorService.createPayment(request);

        assertTrue(result.isSuccessful());
        assertEquals("GatewayB", result.getResponse().getGatewayUsed());
    }

    @Test
    @DisplayName("TC-SAN-003: Idempotency cache hit prevents reprocessing")
    void idempotencyCacheHitSanity() {
        CreatePaymentRequest request = PaymentTestSupport.cardPaymentRequest("san-dup");
        CreatePaymentResponse cached = CreatePaymentResponse.builder()
                .paymentId("PAY-CACHED").status("SUCCESS").gatewayUsed("GatewayA").build();

        when(idempotencyService.checkBeforeProcessing("san-dup"))
                .thenReturn(IdempotencyCheckResult.cacheHit(cached));

        CreatePaymentResult result = paymentOrchestratorService.createPayment(request);

        assertEquals("PAY-CACHED", result.getResponse().getPaymentId());
        verify(paymentPersistenceService, org.mockito.Mockito.never())
                .createPayment(any(), any());
    }
}
