package com.payments.orchestration.routing;

import com.payments.orchestration.entity.PaymentMethod;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Routing Engine — delegates gateway selection to a pluggable {@link PaymentRoutingStrategy}.
 * <p>
 * Acts as the entry point for all routing decisions in the orchestration flow.
 */
@Component
@RequiredArgsConstructor
public class RoutingEngine {

    private final PaymentRoutingStrategy routingStrategy;

    /**
     * Routes a payment method to the appropriate gateway provider.
     *
     * @param paymentMethod the payment method from the request
     * @return the resolved gateway name
     */
    public String route(PaymentMethod paymentMethod) {
        return routingStrategy.resolveGateway(paymentMethod);
    }
}
