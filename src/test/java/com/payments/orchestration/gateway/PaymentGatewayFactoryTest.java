package com.payments.orchestration.gateway;

import com.payments.orchestration.config.PaymentFailoverProperties;
import com.payments.orchestration.exception.FailoverNotConfiguredException;
import com.payments.orchestration.exception.UnknownGatewayException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentGatewayFactoryTest {

    @Mock
    private PaymentGateway gatewayA;

    @Mock
    private PaymentGateway gatewayB;

    private PaymentGatewayFactory factory;

    @BeforeEach
    void setUp() {
        when(gatewayA.getName()).thenReturn("GatewayA");
        when(gatewayB.getName()).thenReturn("GatewayB");

        PaymentFailoverProperties failoverProperties = new PaymentFailoverProperties();
        failoverProperties.setAlternates(Map.of(
                "GatewayA", "GatewayB",
                "GatewayB", "GatewayA"
        ));

        factory = new PaymentGatewayFactory(List.of(gatewayA, gatewayB), failoverProperties);
    }

    @Test
    void shouldResolveGatewayByName() {
        assertEquals("GatewayA", factory.getGateway("GatewayA").getName());
        assertEquals("GatewayB", factory.getGateway("GatewayB").getName());
    }

    @Test
    void shouldReturnFailoverGatewayFromConfig() {
        assertEquals("GatewayB", factory.getFailoverGateway("GatewayA"));
        assertEquals("GatewayA", factory.getFailoverGateway("GatewayB"));
    }

    @Test
    void shouldThrowForUnknownGateway() {
        assertThrows(UnknownGatewayException.class, () -> factory.getGateway("Unknown"));
    }

    @Test
    void shouldThrowWhenFailoverNotConfigured() {
        assertThrows(FailoverNotConfiguredException.class, () -> factory.getFailoverGateway("Unknown"));
    }
}
