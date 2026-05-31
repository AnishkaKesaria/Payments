package com.payments.orchestration.service;

import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.dto.CreatePaymentResponse;
import com.payments.orchestration.dto.CreatePaymentResult;
import com.payments.orchestration.dto.PaymentDetailsResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentOrchestratorService paymentOrchestratorService;

    @InjectMocks
    private PaymentService paymentService;

    @Test
    void shouldDelegateCreatePayment() {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .idempotencyKey("abc123")
                .amount(1000L)
                .currency("INR")
                .paymentMethod(com.payments.orchestration.entity.PaymentMethod.CARD)
                .build();
        CreatePaymentResult expected = CreatePaymentResult.builder()
                .response(CreatePaymentResponse.builder()
                        .paymentId("PAY123")
                        .status("SUCCESS")
                        .gatewayUsed("GatewayA")
                        .build())
                .successful(true)
                .build();
        when(paymentOrchestratorService.createPayment(request)).thenReturn(expected);

        CreatePaymentResult result = paymentService.createPayment(request);

        assertEquals("PAY123", result.getResponse().getPaymentId());
        assertTrue(result.isSuccessful());
        verify(paymentOrchestratorService).createPayment(request);
    }

    @Test
    void shouldDelegateGetPayment() {
        PaymentDetailsResponse expected = PaymentDetailsResponse.builder()
                .paymentId("PAY123")
                .amount(1000L)
                .status("SUCCESS")
                .build();
        when(paymentOrchestratorService.getPayment("PAY123")).thenReturn(expected);

        PaymentDetailsResponse result = paymentService.getPayment("PAY123");

        assertEquals(1000L, result.getAmount());
        verify(paymentOrchestratorService).getPayment("PAY123");
    }
}
