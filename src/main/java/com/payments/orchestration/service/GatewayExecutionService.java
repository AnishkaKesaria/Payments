package com.payments.orchestration.service;

import com.payments.orchestration.config.RetryProperties;
import com.payments.orchestration.dto.GatewayExecutionResult;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentResponse;
import com.payments.orchestration.exception.GatewayBusinessException;
import com.payments.orchestration.exception.TemporaryGatewayException;
import com.payments.orchestration.gateway.PaymentGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Executes gateway calls with exponential backoff retry.
 * <p>
 * Retries only technical failures ({@link TemporaryGatewayException}).
 * Business failures ({@link GatewayBusinessException}) propagate immediately without retry.
 * Maximum attempts and backoff are configurable via {@link RetryProperties}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GatewayExecutionService {

    private final RetryProperties retryProperties;

    /**
     * Executes a payment on the given gateway with up to 3 attempts and exponential backoff.
     *
     * @return execution result including the gateway response and retry metadata
     * @throws TemporaryGatewayException when all retry attempts are exhausted
     * @throws GatewayBusinessException  on permanent business decline (no retry)
     */
    public GatewayExecutionResult execute(PaymentGateway gateway, GatewayPaymentRequest request) {
        int maxAttempts = retryProperties.getMaxAttempts();
        long delayMs = retryProperties.getInitialDelayMs();
        String gatewayName = gateway.getName();
        TemporaryGatewayException lastTechnicalFailure = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                log.info("Gateway invocation: paymentId={} gateway={} attempt={}/{}",
                        request.getPaymentId(), gatewayName, attempt, maxAttempts);

                GatewayPaymentResponse response = gateway.process(request);

                if (attempt > 1) {
                    log.info("Gateway success after retry: paymentId={} gateway={} attempt={}/{}",
                            request.getPaymentId(), gatewayName, attempt, maxAttempts);
                }

                return GatewayExecutionResult.builder()
                        .response(response)
                        .gatewayName(gatewayName)
                        .attemptsUsed(attempt)
                        .succeededOnRetry(attempt > 1)
                        .build();

            } catch (GatewayBusinessException e) {
                log.error("Business failure — no retry: paymentId={} gateway={} attempt={}/{} reason={}",
                        request.getPaymentId(), gatewayName, attempt, maxAttempts, e.getMessage());
                throw e;

            } catch (TemporaryGatewayException e) {
                lastTechnicalFailure = e;
                log.warn("Technical failure — retry eligible: paymentId={} gateway={} attempt={}/{} reason={}",
                        request.getPaymentId(), gatewayName, attempt, maxAttempts, e.getMessage());

                if (attempt < maxAttempts) {
                    log.info("Exponential backoff: paymentId={} gateway={} waitingMs={} nextAttempt={}/{}",
                            request.getPaymentId(), gatewayName, delayMs, attempt + 1, maxAttempts);
                    sleep(delayMs);
                    delayMs = (long) (delayMs * retryProperties.getMultiplier());
                }
            }
        }

        log.error("Retries exhausted: paymentId={} gateway={} totalAttempts={} — eligible for failover",
                request.getPaymentId(), gatewayName, maxAttempts);
        throw lastTechnicalFailure;
    }

    private void sleep(long delayMs) {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TemporaryGatewayException("unknown", "Retry interrupted", e);
        }
    }
}
