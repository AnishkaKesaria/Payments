package com.payments.orchestration.routing;

import com.payments.orchestration.config.PaymentRoutingProperties;
import com.payments.orchestration.entity.PaymentMethod;
import com.payments.orchestration.exception.InvalidPaymentMethodException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Strategy Pattern — resolves gateway from configurable routing rules in {@code application.yml}.
 * <p>
 * Example configuration:
 * <pre>
 * payment:
 *   routing:
 *     rules:
 *       CARD: GatewayA
 *       UPI: GatewayB
 * </pre>
 * Adding a new provider requires only a YAML entry — no code changes.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConfigurableRoutingStrategy implements PaymentRoutingStrategy {

    private final PaymentRoutingProperties routingProperties;

    @Override
    public String resolveGateway(PaymentMethod paymentMethod) {
        String gateway = routingProperties.getRules().get(paymentMethod.name());
        if (gateway == null) {
            throw new InvalidPaymentMethodException(paymentMethod.name());
        }
        log.debug("Routing {} to {}", paymentMethod, gateway);
        return gateway;
    }
}
