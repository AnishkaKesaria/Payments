package com.payments.orchestration.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentResponse;
import com.payments.orchestration.entity.PaymentMethod;
import com.payments.orchestration.exception.GatewayBusinessException;
import com.payments.orchestration.exception.TemporaryGatewayException;

/**
 * Shared test data and helpers for payment orchestration tests.
 */
public final class PaymentTestSupport {

    private PaymentTestSupport() {
    }

    public static CreatePaymentRequest cardPaymentRequest(String idempotencyKey) {
        return CreatePaymentRequest.builder()
                .idempotencyKey(idempotencyKey)
                .amount(1000L)
                .currency("INR")
                .paymentMethod(PaymentMethod.CARD)
                .build();
    }

    public static CreatePaymentRequest upiPaymentRequest(String idempotencyKey) {
        return CreatePaymentRequest.builder()
                .idempotencyKey(idempotencyKey)
                .amount(2500L)
                .currency("INR")
                .paymentMethod(PaymentMethod.UPI)
                .build();
    }

    public static CreatePaymentRequest unsupportedMethodRequest(String idempotencyKey) {
        return CreatePaymentRequest.builder()
                .idempotencyKey(idempotencyKey)
                .amount(1000L)
                .currency("INR")
                .paymentMethod(PaymentMethod.NET_BANKING)
                .build();
    }

    public static GatewayPaymentResponse successResponse(String gatewayName, String paymentId) {
        return GatewayPaymentResponse.builder()
                .paymentId(paymentId)
                .success(true)
                .gatewayName(gatewayName)
                .message("Success via " + gatewayName)
                .build();
    }

    public static TemporaryGatewayException technicalFailure(String gatewayName) {
        return new TemporaryGatewayException(gatewayName, gatewayName + " timeout");
    }

    public static GatewayBusinessException businessFailure(String gatewayName) {
        return new GatewayBusinessException(gatewayName, gatewayName + " declined payment");
    }

    public static String toJson(ObjectMapper mapper, Object value) throws Exception {
        return mapper.writeValueAsString(value);
    }
}
