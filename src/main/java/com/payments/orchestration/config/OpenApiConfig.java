package com.payments.orchestration.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Swagger documentation configuration.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI paymentOrchestrationOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Payment Orchestration API")
                        .description("Payment Orchestration Layer with routing, retry, failover, and idempotency")
                        .version("1.0.0")
                        .contact(new Contact().name("Payments Team")));
    }
}
