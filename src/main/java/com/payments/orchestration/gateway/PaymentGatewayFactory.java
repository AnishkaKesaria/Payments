package com.payments.orchestration.gateway;

import com.payments.orchestration.config.PaymentFailoverProperties;
import com.payments.orchestration.exception.FailoverNotConfiguredException;
import com.payments.orchestration.exception.UnknownGatewayException;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Factory Pattern — creates and resolves {@link PaymentGateway} instances by name.
 * <p>
 * All {@link PaymentGateway} beans are auto-discovered at startup and indexed by
 * {@link PaymentGateway#getName()}. Failover targets are loaded from configuration,
 * so new providers require no factory code changes.
 */
@Component
public class PaymentGatewayFactory {

    private final Map<String, PaymentGateway> gatewaysByName;
    private final PaymentFailoverProperties failoverProperties;

    public PaymentGatewayFactory(List<PaymentGateway> gateways,
                                 PaymentFailoverProperties failoverProperties) {
        this.gatewaysByName = gateways.stream()
                .collect(Collectors.toMap(PaymentGateway::getName, Function.identity()));
        this.failoverProperties = failoverProperties;
    }

    /**
     * Resolves a registered gateway by its unique name.
     *
     * @param gatewayName the gateway identifier (e.g. {@code GatewayA})
     * @return the matching gateway connector
     * @throws UnknownGatewayException if no gateway is registered with the given name
     */
    public PaymentGateway getGateway(String gatewayName) {
        PaymentGateway gateway = gatewaysByName.get(gatewayName);
        if (gateway == null) {
            throw new UnknownGatewayException(gatewayName);
        }
        return gateway;
    }

    /**
     * Returns the configured failover target for a primary gateway.
     *
     * @param gatewayName the primary gateway that failed
     * @return the failover gateway name
     * @throws FailoverNotConfiguredException if no alternate is configured
     */
    public String getFailoverGateway(String gatewayName) {
        String alternate = failoverProperties.getAlternates().get(gatewayName);
        if (alternate == null) {
            throw new FailoverNotConfiguredException(gatewayName);
        }
        return alternate;
    }

    /**
     * @return an unmodifiable view of all registered gateway names
     */
    public Set<String> getRegisteredGatewayNames() {
        return Collections.unmodifiableSet(gatewaysByName.keySet());
    }
}
