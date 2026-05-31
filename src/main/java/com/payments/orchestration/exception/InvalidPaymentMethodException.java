package com.payments.orchestration.exception;

/**
 * Thrown when no routing rule exists for the given payment method.
 */
public class InvalidPaymentMethodException extends PaymentClientException {

    public InvalidPaymentMethodException(String paymentMethod) {
        super("No routing rule configured for payment method: " + paymentMethod);
    }
}
