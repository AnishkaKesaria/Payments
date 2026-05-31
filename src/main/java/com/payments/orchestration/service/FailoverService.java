package com.payments.orchestration.service;

import com.payments.orchestration.dto.FailoverExecutionResult;
import com.payments.orchestration.dto.GatewayExecutionResult;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.entity.FailoverAttempt;
import com.payments.orchestration.exception.GatewayBusinessException;
import com.payments.orchestration.exception.PaymentProcessingException;
import com.payments.orchestration.exception.TemporaryGatewayException;
import com.payments.orchestration.gateway.PaymentGateway;
import com.payments.orchestration.gateway.PaymentGatewayFactory;
import com.payments.orchestration.repository.FailoverAttemptRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates gateway execution with automatic failover when primary gateway retries are exhausted.
 * <p>
 * Flow: primary gateway (with retry) → on technical failure exhaustion → failover gateway (with retry).
 * Business failures on either gateway do not trigger failover.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FailoverService {

    private final PaymentGatewayFactory gatewayFactory;
    private final GatewayExecutionService gatewayExecutionService;
    private final FailoverAttemptRepository failoverAttemptRepository;

    /**
     * Executes payment on the primary gateway, failing over to the configured alternate
     * when all retry attempts on the primary are exhausted due to technical failures.
     */
    public FailoverExecutionResult executeWithFailover(String primaryGatewayName,
                                                       GatewayPaymentRequest request) {
        try {
            PaymentGateway primaryGateway = gatewayFactory.getGateway(primaryGatewayName);
            GatewayExecutionResult result = gatewayExecutionService.execute(primaryGateway, request);

            log.info("Payment processed on primary gateway: paymentId={} gateway={} attempts={}",
                    request.getPaymentId(), primaryGatewayName, result.getAttemptsUsed());

            return FailoverExecutionResult.builder()
                    .response(result.getResponse())
                    .primaryGateway(primaryGatewayName)
                    .processingGateway(primaryGatewayName)
                    .failedOver(false)
                    .build();

        } catch (TemporaryGatewayException ex) {
            log.warn("Primary gateway retries exhausted — initiating failover: paymentId={} primary={} reason={}",
                    request.getPaymentId(), primaryGatewayName, ex.getMessage());
            return attemptFailover(primaryGatewayName, request, ex.getMessage());

        } catch (GatewayBusinessException ex) {
            log.error("Business failure on primary — no failover: paymentId={} gateway={} reason={}",
                    request.getPaymentId(), primaryGatewayName, ex.getMessage());
            throw ex;
        }
    }

    @Transactional
    protected FailoverExecutionResult attemptFailover(String primaryGatewayName,
                                                      GatewayPaymentRequest request,
                                                      String reason) {
        String failoverGatewayName = gatewayFactory.getFailoverGateway(primaryGatewayName);
        log.warn("Failover triggered: paymentId={} {} -> {} reason={}",
                request.getPaymentId(), primaryGatewayName, failoverGatewayName, reason);

        boolean success = false;
        GatewayExecutionResult executionResult = null;
        String failureReason = reason;

        try {
            PaymentGateway failoverGateway = gatewayFactory.getGateway(failoverGatewayName);
            executionResult = gatewayExecutionService.execute(failoverGateway, request);
            success = true;

            log.info("Failover succeeded: paymentId={} primary={} processingGateway={} attempts={}",
                    request.getPaymentId(), primaryGatewayName, failoverGatewayName,
                    executionResult.getAttemptsUsed());

            return FailoverExecutionResult.builder()
                    .response(executionResult.getResponse())
                    .primaryGateway(primaryGatewayName)
                    .processingGateway(failoverGatewayName)
                    .failedOver(true)
                    .build();

        } catch (TemporaryGatewayException ex) {
            failureReason = ex.getMessage();
            log.error("Failover gateway retries exhausted: paymentId={} primary={} failover={}",
                    request.getPaymentId(), primaryGatewayName, failoverGatewayName, ex);
            throw new PaymentProcessingException(
                    "Payment failed on primary and failover gateways after all retries", ex);

        } catch (GatewayBusinessException ex) {
            failureReason = ex.getMessage();
            log.error("Business failure on failover gateway: paymentId={} gateway={} reason={}",
                    request.getPaymentId(), failoverGatewayName, ex.getMessage());
            throw ex;

        } finally {
            persistFailoverAttempt(request.getPaymentId(), primaryGatewayName,
                    failoverGatewayName, failureReason, success);
        }
    }

    private void persistFailoverAttempt(String paymentId,
                                        String primaryGateway,
                                        String failoverGateway,
                                        String reason,
                                        boolean success) {
        FailoverAttempt attempt = FailoverAttempt.builder()
                .paymentId(paymentId)
                .primaryGateway(primaryGateway)
                .failoverGateway(failoverGateway)
                .reason(reason)
                .success(success)
                .build();
        failoverAttemptRepository.save(attempt);
        log.info("Failover attempt persisted: paymentId={} primary={} failover={} success={}",
                paymentId, primaryGateway, failoverGateway, success);
    }
}
