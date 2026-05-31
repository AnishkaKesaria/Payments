package com.payments.orchestration.controller;

import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.dto.CreatePaymentResponse;
import com.payments.orchestration.dto.CreatePaymentResult;
import com.payments.orchestration.dto.PaymentDetailsResponse;
import com.payments.orchestration.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for payment APIs.
 * Keeps HTTP concerns only — all orchestration logic lives in the service layer.
 */
@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
@Tag(name = "Payments", description = "Payment orchestration APIs")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    @Operation(summary = "Create a payment", description = "Processes a payment with idempotency, routing, retry, and failover")
    public ResponseEntity<CreatePaymentResponse> createPayment(
            @Valid @RequestBody CreatePaymentRequest request) {
        CreatePaymentResult result = paymentService.createPayment(request);
        HttpStatus status = result.isSuccessful() ? HttpStatus.CREATED : HttpStatus.UNPROCESSABLE_ENTITY;
        return ResponseEntity.status(status).body(result.getResponse());
    }

    @GetMapping("/{paymentId}")
    @Operation(summary = "Get payment details", description = "Fetches payment by payment ID")
    public ResponseEntity<PaymentDetailsResponse> getPayment(@PathVariable String paymentId) {
        return ResponseEntity.ok(paymentService.getPayment(paymentId));
    }
}
