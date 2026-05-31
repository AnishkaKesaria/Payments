package com.payments.orchestration.repository;

import com.payments.orchestration.entity.FailoverAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Spring Data JPA repository for gateway failover attempt records.
 */
@Repository
public interface FailoverAttemptRepository extends JpaRepository<FailoverAttempt, Long> {

    List<FailoverAttempt> findByPaymentIdOrderByCreatedAtAsc(String paymentId);
}
