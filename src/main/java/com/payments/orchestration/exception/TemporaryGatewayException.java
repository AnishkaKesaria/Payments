package com.payments.orchestration.exception;

/**
 * Thrown when a gateway experiences a technical/transient failure (timeout, outage, network error).
 * Eligible for retry with exponential backoff and subsequent failover.
 * Business failures ({@link GatewayBusinessException}) are never retried.
 */
public class TemporaryGatewayException extends PaymentGatewayException {

    private final String gatewayName;

    public TemporaryGatewayException(String gatewayName, String message) {
        super(message);
        this.gatewayName = gatewayName;
    }

    public TemporaryGatewayException(String gatewayName, String message, Throwable cause) {
        super(message, cause);
        this.gatewayName = gatewayName;
    }

    public String getGatewayName() {
        return gatewayName;
    }
}
