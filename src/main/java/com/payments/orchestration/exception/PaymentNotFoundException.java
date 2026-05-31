package com.payments.orchestration.exception;

/**
 * Thrown when a payment cannot be found by its identifier.
 */
public class PaymentNotFoundException extends PaymentClientException {

    public PaymentNotFoundException(String paymentId) {
        super("Payment not found with id: " + paymentId);
    }
}
