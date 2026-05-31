package com.payments.orchestration.service;

import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.dto.CreatePaymentResponse;
import com.payments.orchestration.dto.CreatePaymentResult;
import com.payments.orchestration.dto.FailoverExecutionResult;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.dto.PaymentDetailsResponse;
import com.payments.orchestration.entity.Payment;
import com.payments.orchestration.entity.PaymentStatus;
import com.payments.orchestration.exception.GatewayBusinessException;
import com.payments.orchestration.exception.PaymentNotFoundException;
import com.payments.orchestration.exception.PaymentProcessingException;
import com.payments.orchestration.idempotency.IdempotencyCheckResult;
import com.payments.orchestration.routing.RoutingEngine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Orchestration Engine — coordinates the full payment lifecycle with consistent status tracking.
 * Idempotency lookup always occurs before payment processing begins.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentOrchestratorService {

    private final RoutingEngine routingEngine;
    private final FailoverService failoverService;
    private final PaymentPersistenceService paymentPersistenceService;
    private final IdempotencyService idempotencyService;
    private final PaymentStatusTracker paymentStatusTracker;

    @Transactional
    public CreatePaymentResult createPayment(CreatePaymentRequest request) {
        String idempotencyKey = request.getIdempotencyKey();
        IdempotencyCheckResult checkResult = idempotencyService.checkBeforeProcessing(idempotencyKey);

        CreatePaymentResponse response = switch (checkResult.getStatus()) {
            case CACHE_HIT, CONCURRENT_COMPLETED -> checkResult.getResponse().orElseThrow();
            case LOCK_ACQUIRED -> processNewPayment(request);
        };

        boolean successful = PaymentStatus.SUCCESS.name().equals(response.getStatus());
        return CreatePaymentResult.builder().response(response).successful(successful).build();
    }

    public PaymentDetailsResponse getPayment(String paymentId) {
        Payment payment = paymentPersistenceService.findByPaymentId(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
        return PaymentResponseMapper.toDetailsResponse(payment);
    }

    private CreatePaymentResponse processNewPayment(CreatePaymentRequest request) {
        String idempotencyKey = request.getIdempotencyKey();

        try {
            Optional<Payment> existingPayment =
                    paymentPersistenceService.findByIdempotencyKey(idempotencyKey);
            if (existingPayment.isPresent()) {
                CreatePaymentResponse response = PaymentResponseMapper.toCreateResponse(existingPayment.get());
                idempotencyService.storeResponse(idempotencyKey, response);
                return response;
            }

            String paymentId = generatePaymentId();
            Payment payment = paymentPersistenceService.createPayment(request, paymentId);
            paymentStatusTracker.recordTransition(paymentId, PaymentStatus.INITIATED);

            payment = paymentPersistenceService.updateStatus(payment, PaymentStatus.PROCESSING);
            paymentStatusTracker.recordTransition(paymentId, PaymentStatus.PROCESSING);

            String primaryGateway = routingEngine.route(request.getPaymentMethod());
            log.info("Payment routed: paymentId={} primaryGateway={}", paymentId, primaryGateway);

            GatewayPaymentRequest gatewayRequest = PaymentResponseMapper.toGatewayRequest(request, paymentId);

            try {
                FailoverExecutionResult executionResult =
                        failoverService.executeWithFailover(primaryGateway, gatewayRequest);

                String processingGateway = executionResult.getProcessingGateway();
                log.info("Payment completed: paymentId={} processingGateway={} failedOver={}",
                        paymentId, processingGateway, executionResult.isFailedOver());

                payment = paymentPersistenceService.markSuccess(payment, processingGateway);
                paymentStatusTracker.recordTransition(paymentId, PaymentStatus.SUCCESS);

                CreatePaymentResponse response = PaymentResponseMapper.toCreateResponse(
                        paymentId, PaymentStatus.SUCCESS, processingGateway);
                idempotencyService.storeResponse(idempotencyKey, response);
                return response;

            } catch (GatewayBusinessException ex) {
                String failedGateway = ex.getGatewayName() != null ? ex.getGatewayName() : primaryGateway;
                return handleFailure(payment, paymentId, failedGateway, idempotencyKey, ex);

            } catch (PaymentProcessingException ex) {
                paymentPersistenceService.markFailed(payment, primaryGateway);
                paymentStatusTracker.recordTransition(paymentId, PaymentStatus.FAILED);
                CreatePaymentResponse failedResponse = PaymentResponseMapper.toCreateResponse(
                        paymentId, PaymentStatus.FAILED, primaryGateway);
                idempotencyService.storeResponse(idempotencyKey, failedResponse);
                throw ex;
            }
        } catch (RuntimeException ex) {
            idempotencyService.releaseProcessingLock(idempotencyKey);
            throw ex;
        }
    }

    private CreatePaymentResponse handleFailure(Payment payment,
                                                String paymentId,
                                                String gatewayUsed,
                                                String idempotencyKey,
                                                GatewayBusinessException ex) {
        paymentPersistenceService.markFailed(payment, gatewayUsed);
        paymentStatusTracker.recordTransition(paymentId, PaymentStatus.FAILED);

        log.info("Payment failed: paymentId={} gateway={} status=FAILED", paymentId, gatewayUsed);

        CreatePaymentResponse response = PaymentResponseMapper.toCreateResponse(
                paymentId, PaymentStatus.FAILED, gatewayUsed);
        idempotencyService.storeResponse(idempotencyKey, response);
        throw new PaymentProcessingException(ex.getMessage(), ex);
    }

    private String generatePaymentId() {
        return "PAY" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    }
}
