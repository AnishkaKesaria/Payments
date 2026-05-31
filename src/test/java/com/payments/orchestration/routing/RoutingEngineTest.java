package com.payments.orchestration.routing;

import com.payments.orchestration.config.PaymentRoutingProperties;
import com.payments.orchestration.entity.PaymentMethod;
import com.payments.orchestration.exception.InvalidPaymentMethodException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RoutingEngineTest {

    private RoutingEngine routingEngine;

    @BeforeEach
    void setUp() {
        PaymentRoutingProperties properties = new PaymentRoutingProperties();
        properties.setRules(Map.of(
                "CARD", "GatewayA",
                "UPI", "GatewayB",
                "NET_BANKING", "GatewayA"
        ));
        ConfigurableRoutingStrategy strategy = new ConfigurableRoutingStrategy(properties);
        routingEngine = new RoutingEngine(strategy);
    }

    @Test
    void shouldRouteCardToGatewayA() {
        assertEquals("GatewayA", routingEngine.route(PaymentMethod.CARD));
    }

    @Test
    void shouldRouteUpiToGatewayB() {
        assertEquals("GatewayB", routingEngine.route(PaymentMethod.UPI));
    }

    @Test
    void shouldRouteNetBankingToGatewayA() {
        assertEquals("GatewayA", routingEngine.route(PaymentMethod.NET_BANKING));
    }

    @Test
    void shouldThrowForUnconfiguredPaymentMethod() {
        PaymentRoutingProperties properties = new PaymentRoutingProperties();
        properties.setRules(Map.of("CARD", "GatewayA"));
        RoutingEngine engine = new RoutingEngine(new ConfigurableRoutingStrategy(properties));

        assertThrows(InvalidPaymentMethodException.class,
                () -> engine.route(PaymentMethod.UPI));
    }
}
