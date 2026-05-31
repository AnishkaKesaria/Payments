package com.payments.orchestration.integration;

import com.payments.orchestration.gateway.PaymentGateway;
import org.mockito.Mockito;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

import static org.mockito.Mockito.when;

/**
 * Test gateway beans with stable names for {@link com.payments.orchestration.gateway.PaymentGatewayFactory}.
 */
@TestConfiguration
@Profile("test")
public class IntegrationTestGatewayConfig {

    @Bean
    PaymentGateway testGatewayA() {
        PaymentGateway gateway = Mockito.mock(PaymentGateway.class);
        when(gateway.getName()).thenReturn("GatewayA");
        return gateway;
    }

    @Bean
    PaymentGateway testGatewayB() {
        PaymentGateway gateway = Mockito.mock(PaymentGateway.class);
        when(gateway.getName()).thenReturn("GatewayB");
        return gateway;
    }
}
