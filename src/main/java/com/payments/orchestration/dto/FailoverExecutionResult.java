package com.payments.orchestration.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Result of payment processing through primary and optional failover gateways.
 * Contains the gateway that ultimately processed (or last attempted) the payment.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FailoverExecutionResult {

    private GatewayPaymentResponse response;
    private String primaryGateway;
    private String processingGateway;
    private boolean failedOver;
}
