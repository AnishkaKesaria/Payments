package com.payments.orchestration.exception;

/**
 * Thrown when no failover target is configured for a gateway.
 */
public class FailoverNotConfiguredException extends PaymentProcessingException {

    public FailoverNotConfiguredException(String gatewayName) {
        super("No failover gateway configured for: " + gatewayName);
    }
}
