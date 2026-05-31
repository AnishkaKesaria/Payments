package com.payments.orchestration.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Internal response payload received from payment gateway providers.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatewayPaymentResponse {

    private String paymentId;
    private boolean success;
    private String gatewayName;
    private String message;
}
