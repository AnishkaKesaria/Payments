package com.payments.orchestration.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Result of a gateway execution including retry metadata.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GatewayExecutionResult {

    private GatewayPaymentResponse response;
    private String gatewayName;
    private int attemptsUsed;
    private boolean succeededOnRetry;
}
