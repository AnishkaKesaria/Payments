package com.payments.orchestration.service;

import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.dto.CreatePaymentResult;
import com.payments.orchestration.dto.PaymentDetailsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Service layer facade for payment operations.
 * Delegates orchestration to {@link PaymentOrchestratorService} while keeping
 * the controller free of business logic.
 */
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentOrchestratorService paymentOrchestratorService;

    /**
     * Creates a payment with full orchestration (routing, retry, failover, idempotency).
     */
    public CreatePaymentResult createPayment(CreatePaymentRequest request) {
        return paymentOrchestratorService.createPayment(request);
    }

    /**
     * Fetches payment details by payment ID.
     */
    public PaymentDetailsResponse getPayment(String paymentId) {
        return paymentOrchestratorService.getPayment(paymentId);
    }
}
