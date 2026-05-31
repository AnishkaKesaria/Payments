package com.payments.orchestration.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * Configuration properties for payment method → gateway routing rules.
 */
@Configuration
@ConfigurationProperties(prefix = "payment.routing")
@Getter
@Setter
public class PaymentRoutingProperties {

    private Map<String, String> rules = new HashMap<>();
}
