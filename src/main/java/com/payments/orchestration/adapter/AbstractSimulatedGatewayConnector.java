package com.payments.orchestration.adapter;

import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentResponse;
import com.payments.orchestration.exception.GatewayBusinessException;
import com.payments.orchestration.exception.TemporaryGatewayException;
import com.payments.orchestration.gateway.PaymentGateway;
import lombok.extern.slf4j.Slf4j;

import java.util.Random;
import java.util.concurrent.TimeoutException;

/**
 * Adapter Pattern — base class for simulated gateway connectors.
 * <p>
 * Adapts external provider APIs to the internal {@link PaymentGateway} interface.
 * Subclasses only supply provider-specific metadata; shared simulation logic lives here.
 */
@Slf4j
public abstract class AbstractSimulatedGatewayConnector implements PaymentGateway {

    private static final double OUTAGE_THRESHOLD = 0.05;
    private static final double TIMEOUT_THRESHOLD = 0.08;

    private final Random random;
    private final double successRate;

    protected AbstractSimulatedGatewayConnector(Random random, double successRate) {
        this.random = random;
        this.successRate = successRate;
    }

    /**
     * @return the unique gateway identifier (e.g. {@code GatewayA})
     */
    protected abstract String gatewayName();

    /**
     * @return the decline message used when simulating a business failure
     */
    protected abstract String declineMessage();

    /**
     * @return the success message returned on successful processing
     */
    protected abstract String successMessage();

    @Override
    public String getName() {
        return gatewayName();
    }

    @Override
    public GatewayPaymentResponse process(GatewayPaymentRequest request) {
        log.info("{} processing payment {}", gatewayName(), request.getPaymentId());
        simulateNetworkDelay();

        double roll = random.nextDouble();
        if (roll < OUTAGE_THRESHOLD) {
            throw new TemporaryGatewayException(gatewayName(), gatewayName() + " temporary outage");
        }
        if (roll < TIMEOUT_THRESHOLD) {
            throw new TemporaryGatewayException(gatewayName(), gatewayName() + " timeout",
                    new TimeoutException(gatewayName() + " request timed out"));
        }
        if (roll >= successRate) {
            throw new GatewayBusinessException(gatewayName(),
                    gatewayName() + " declined payment: " + declineMessage());
        }

        return GatewayPaymentResponse.builder()
                .paymentId(request.getPaymentId())
                .success(true)
                .gatewayName(gatewayName())
                .message(successMessage())
                .build();
    }

    private void simulateNetworkDelay() {
        try {
            Thread.sleep(10 + random.nextInt(20));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
