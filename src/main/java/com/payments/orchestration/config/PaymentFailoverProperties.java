package com.payments.orchestration.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * Configuration properties for gateway failover mappings.
 * Maps each primary gateway to its failover target.
 */
@Configuration
@ConfigurationProperties(prefix = "payment.failover")
@Getter
@Setter
public class PaymentFailoverProperties {

    private Map<String, String> alternates = new HashMap<>();
}
