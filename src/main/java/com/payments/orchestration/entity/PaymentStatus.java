package com.payments.orchestration.entity;

/**
 * Lifecycle states for a payment transaction.
 */
public enum PaymentStatus {
    INITIATED,
    PROCESSING,
    SUCCESS,
    FAILED
}
