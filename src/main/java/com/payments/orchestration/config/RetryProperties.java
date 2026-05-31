package com.payments.orchestration.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration properties for gateway retry behaviour.
 */
@Configuration
@ConfigurationProperties(prefix = "payment.retry")
@Getter
@Setter
public class RetryProperties {

    private int maxAttempts = 3;
    private long initialDelayMs = 100;
    private double multiplier = 2.0;
}
