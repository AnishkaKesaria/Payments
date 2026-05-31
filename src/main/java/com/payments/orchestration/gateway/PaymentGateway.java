package com.payments.orchestration.gateway;

import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentResponse;

/**
 * Provider abstraction for payment gateways.
 * <p>
 * All external payment providers are accessed through this interface.
 * Connectors in the {@code adapter} package implement this contract.
 */
public interface PaymentGateway {

    /**
     * @return the unique gateway identifier used in routing and failover configuration
     */
    String getName();

    /**
     * Processes a payment through this gateway provider.
     *
     * @param request the payment details to process
     * @return the gateway processing result
     */
    GatewayPaymentResponse process(GatewayPaymentRequest request);
}
