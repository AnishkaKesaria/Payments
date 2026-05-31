package com.payments.orchestration.adapter;

import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentResponse;
import com.payments.orchestration.exception.GatewayBusinessException;
import com.payments.orchestration.exception.TemporaryGatewayException;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GatewayConnectorTest {

    @Test
    void gatewayAConnectorShouldReturnCorrectName() {
        GatewayAConnector connector = new GatewayAConnector(new Random(1), 0.90);
        assertEquals("GatewayA", connector.getName());
    }

    @Test
    void gatewayBConnectorShouldReturnCorrectName() {
        GatewayBConnector connector = new GatewayBConnector(new Random(1), 0.90);
        assertEquals("GatewayB", connector.getName());
    }

    @Test
    void gatewayAConnectorShouldSucceedWithHighSuccessRate() {
        GatewayAConnector connector = new GatewayAConnector(fixedRandom(0.50), 0.90);
        GatewayPaymentRequest request = buildRequest();

        GatewayPaymentResponse response = connector.process(request);

        assertTrue(response.isSuccess());
        assertEquals("GatewayA", response.getGatewayName());
    }

    @Test
    void gatewayAConnectorShouldThrowBusinessExceptionWithLowSuccessRate() {
        GatewayAConnector connector = new GatewayAConnector(fixedRandom(0.95), 0.90);
        GatewayPaymentRequest request = buildRequest();

        assertThrows(GatewayBusinessException.class, () -> connector.process(request));
    }

    @Test
    void gatewayAConnectorShouldThrowTemporaryException() {
        GatewayAConnector connector = new GatewayAConnector(fixedRandom(0.02), 0.90);
        GatewayPaymentRequest request = buildRequest();

        assertThrows(TemporaryGatewayException.class, () -> connector.process(request));
    }

    @RepeatedTest(20)
    void gatewayConnectorsShouldSimulateMixedOutcomes() {
        GatewayBConnector connector = new GatewayBConnector(new Random(), 0.90);
        GatewayPaymentRequest request = buildRequest();

        assertDoesNotThrow(() -> {
            try {
                connector.process(request);
            } catch (TemporaryGatewayException | GatewayBusinessException ignored) {
                // expected simulated failures
            }
        });
    }

    private GatewayPaymentRequest buildRequest() {
        return GatewayPaymentRequest.builder()
                .paymentId("PAY1")
                .amount(100L)
                .currency("INR")
                .paymentMethod("CARD")
                .build();
    }

    private Random fixedRandom(double value) {
        return new Random() {
            @Override
            public double nextDouble() {
                return value;
            }

            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
    }
}
