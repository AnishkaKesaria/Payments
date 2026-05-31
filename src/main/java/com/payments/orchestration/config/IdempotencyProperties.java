package com.payments.orchestration.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration properties for idempotency storage and concurrency control.
 */
@Configuration
@ConfigurationProperties(prefix = "payment.idempotency")
@Getter
@Setter
public class IdempotencyProperties {

    /** TTL for completed idempotency records (response cache). Default: 24 hours. */
    private int ttlHours = 24;

    /** TTL for in-flight processing locks. Prevents stale locks blocking forever. Default: 5 minutes. */
    private int processingLockTtlMinutes = 5;

    /** Max poll attempts when waiting for a concurrent request to complete. */
    private int waitMaxAttempts = 20;

    /** Interval between polls when waiting for concurrent completion (milliseconds). */
    private long waitIntervalMs = 100;
}
