package com.payments.orchestration.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Wraps a create-payment response with its outcome for HTTP status resolution in the controller layer.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreatePaymentResult {

    private CreatePaymentResponse response;
    private boolean successful;
}
