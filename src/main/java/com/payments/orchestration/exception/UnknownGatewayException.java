package com.payments.orchestration.exception;

/**
 * Thrown when a requested gateway is not registered in the factory.
 */
public class UnknownGatewayException extends PaymentProcessingException {

    public UnknownGatewayException(String gatewayName) {
        super("Unknown gateway: " + gatewayName);
    }
}
