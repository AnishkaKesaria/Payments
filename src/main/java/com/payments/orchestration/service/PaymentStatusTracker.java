package com.payments.orchestration.service;

import com.payments.orchestration.entity.PaymentStatus;
import com.payments.orchestration.entity.PaymentStatusHistory;
import com.payments.orchestration.repository.PaymentStatusHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records payment status transitions for audit and lifecycle tracking.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentStatusTracker {

    private final PaymentStatusHistoryRepository statusHistoryRepository;

    @Transactional
    public void recordTransition(String paymentId, PaymentStatus status) {
        PaymentStatusHistory history = PaymentStatusHistory.builder()
                .paymentId(paymentId)
                .status(status)
                .build();
        statusHistoryRepository.save(history);
        log.info("Payment {} transitioned to {}", paymentId, status);
    }
}
