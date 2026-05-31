package com.payments.orchestration.routing;

import com.payments.orchestration.entity.PaymentMethod;

/**
 * Strategy Pattern — defines how a payment method is mapped to a gateway provider.
 * <p>
 * Implementations are interchangeable without modifying the {@link RoutingEngine}.
 * Add a new strategy bean to support alternative routing logic (e.g. amount-based, region-based).
 */
public interface PaymentRoutingStrategy {

    /**
     * Resolves the gateway name for the given payment method.
     *
     * @param paymentMethod the payment method to route
     * @return the gateway name (e.g. {@code GatewayA})
     */
    String resolveGateway(PaymentMethod paymentMethod);
}
