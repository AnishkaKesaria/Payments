package com.payments.orchestration.adapter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Random;

/**
 * Adapter Pattern — connects to simulated external Gateway A provider.
 * <p>
 * To add a new provider, create a similar {@code @Component} extending
 * {@link AbstractSimulatedGatewayConnector} and register a routing rule in {@code application.yml}.
 */
@Component
@Profile("!test")
public class GatewayAConnector extends AbstractSimulatedGatewayConnector {

    @Autowired
    public GatewayAConnector(@Value("${payment.gateway.success-rate:0.90}") double successRate) {
        super(new Random(), successRate);
    }

    GatewayAConnector(Random random, double successRate) {
        super(random, successRate);
    }

    @Override
    protected String gatewayName() {
        return "GatewayA";
    }

    @Override
    protected String declineMessage() {
        return "insufficient funds";
    }

    @Override
    protected String successMessage() {
        return "Payment processed successfully via GatewayA";
    }
}
