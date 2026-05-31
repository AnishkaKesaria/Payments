package com.payments.orchestration.service;

import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.entity.Payment;
import com.payments.orchestration.entity.PaymentStatus;
import com.payments.orchestration.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Persistence service for payment entities — handles CRUD and status transitions.
 */
@Service
@RequiredArgsConstructor
public class PaymentPersistenceService {

    private final PaymentRepository paymentRepository;

    @Transactional
    public Payment createPayment(CreatePaymentRequest request, String paymentId) {
        Payment payment = Payment.builder()
                .paymentId(paymentId)
                .idempotencyKey(request.getIdempotencyKey())
                .amount(request.getAmount())
                .currency(request.getCurrency())
                .paymentMethod(request.getPaymentMethod())
                .status(PaymentStatus.INITIATED)
                .build();
        return paymentRepository.save(payment);
    }

    @Transactional
    public Payment updateStatus(Payment payment, PaymentStatus status) {
        payment.setStatus(status);
        return paymentRepository.save(payment);
    }

    @Transactional
    public Payment markSuccess(Payment payment, String gatewayUsed) {
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setGatewayUsed(gatewayUsed);
        return paymentRepository.save(payment);
    }

    @Transactional
    public Payment markFailed(Payment payment) {
        payment.setStatus(PaymentStatus.FAILED);
        return paymentRepository.save(payment);
    }

    @Transactional
    public Payment markFailed(Payment payment, String gatewayUsed) {
        payment.setStatus(PaymentStatus.FAILED);
        payment.setGatewayUsed(gatewayUsed);
        return paymentRepository.save(payment);
    }

    public Optional<Payment> findByPaymentId(String paymentId) {
        return paymentRepository.findByPaymentId(paymentId);
    }

    public Optional<Payment> findByIdempotencyKey(String idempotencyKey) {
        return paymentRepository.findByIdempotencyKey(idempotencyKey);
    }
}
