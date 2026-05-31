package com.payments.orchestration.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Internal request payload sent to payment gateway providers.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatewayPaymentRequest {

    private String paymentId;
    private Long amount;
    private String currency;
    private String paymentMethod;
}
