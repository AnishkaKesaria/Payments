package com.payments.orchestration.service;

import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.dto.CreatePaymentResponse;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.PaymentDetailsResponse;
import com.payments.orchestration.entity.Payment;
import com.payments.orchestration.entity.PaymentStatus;

/**
 * Maps domain entities and requests to API response DTOs.
 * Centralises response construction to avoid duplication across orchestration paths.
 */
public final class PaymentResponseMapper {

    private PaymentResponseMapper() {
    }

    /**
     * Builds a create-payment response from payment state.
     */
    public static CreatePaymentResponse toCreateResponse(String paymentId,
                                                         PaymentStatus status,
                                                         String gatewayUsed) {
        return CreatePaymentResponse.builder()
                .paymentId(paymentId)
                .status(status.name())
                .gatewayUsed(gatewayUsed)
                .build();
    }

    /**
     * Builds a create-payment response from a persisted payment entity.
     */
    public static CreatePaymentResponse toCreateResponse(Payment payment) {
        return CreatePaymentResponse.builder()
                .paymentId(payment.getPaymentId())
                .status(payment.getStatus().name())
                .gatewayUsed(payment.getGatewayUsed())
                .build();
    }

    /**
     * Builds a payment details response for GET requests.
     */
    public static PaymentDetailsResponse toDetailsResponse(Payment payment) {
        return PaymentDetailsResponse.builder()
                .paymentId(payment.getPaymentId())
                .amount(payment.getAmount())
                .status(payment.getStatus().name())
                .build();
    }

    /**
     * Builds an internal gateway request from a create-payment request.
     */
    public static GatewayPaymentRequest toGatewayRequest(CreatePaymentRequest request,
                                                         String paymentId) {
        return GatewayPaymentRequest.builder()
                .paymentId(paymentId)
                .amount(request.getAmount())
                .currency(request.getCurrency())
                .paymentMethod(request.getPaymentMethod().name())
                .build();
    }
}
