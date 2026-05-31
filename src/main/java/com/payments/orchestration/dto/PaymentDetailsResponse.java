package com.payments.orchestration.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response body for payment detail retrieval.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentDetailsResponse {

    private String paymentId;
    private Long amount;
    private String status;
}
