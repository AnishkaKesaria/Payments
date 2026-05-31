package com.payments.orchestration.adapter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Random;

/**
 * Adapter Pattern — connects to simulated external Gateway B provider.
 * <p>
 * To add a new provider, create a similar {@code @Component} extending
 * {@link AbstractSimulatedGatewayConnector} and register a routing rule in {@code application.yml}.
 */
@Component
@Profile("!test")
public class GatewayBConnector extends AbstractSimulatedGatewayConnector {

    @Autowired
    public GatewayBConnector(@Value("${payment.gateway.success-rate:0.90}") double successRate) {
        super(new Random(), successRate);
    }

    GatewayBConnector(Random random, double successRate) {
        super(random, successRate);
    }

    @Override
    protected String gatewayName() {
        return "GatewayB";
    }

    @Override
    protected String declineMessage() {
        return "card expired";
    }

    @Override
    protected String successMessage() {
        return "Payment processed successfully via GatewayB";
    }
}
