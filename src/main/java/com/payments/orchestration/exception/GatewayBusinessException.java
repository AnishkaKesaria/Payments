package com.payments.orchestration.exception;

/**
 * Thrown when a gateway permanently declines a payment (e.g. insufficient funds).
 * Not retried and does not trigger failover.
 */
public class GatewayBusinessException extends PaymentGatewayException {

    private final String gatewayName;

    public GatewayBusinessException(String gatewayName, String message) {
        super(message);
        this.gatewayName = gatewayName;
    }

    public GatewayBusinessException(String gatewayName, String message, Throwable cause) {
        super(message, cause);
        this.gatewayName = gatewayName;
    }

    public String getGatewayName() {
        return gatewayName;
    }
}
