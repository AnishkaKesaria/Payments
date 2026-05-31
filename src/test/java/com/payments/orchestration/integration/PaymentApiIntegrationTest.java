package com.payments.orchestration.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.orchestration.dto.CreatePaymentRequest;
import com.payments.orchestration.dto.GatewayPaymentRequest;
import com.payments.orchestration.gateway.PaymentGateway;
import com.payments.orchestration.gateway.PaymentGatewayFactory;
import com.payments.orchestration.support.PaymentTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests exercising the full HTTP → orchestration → persistence stack.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(IntegrationTestGatewayConfig.class)
@Tag("integration")
class PaymentApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentGatewayFactory gatewayFactory;

    private PaymentGateway gatewayA;
    private PaymentGateway gatewayB;

    @BeforeEach
    void setUp() {
        gatewayA = gatewayFactory.getGateway("GatewayA");
        gatewayB = gatewayFactory.getGateway("GatewayB");
        Mockito.reset(gatewayA, gatewayB);
        when(gatewayA.getName()).thenReturn("GatewayA");
        when(gatewayB.getName()).thenReturn("GatewayB");
    }

    @Test
    @DisplayName("TC-INT-001: Successful CARD payment routes to GatewayA")
    void shouldProcessSuccessfulCardPayment() throws Exception {
        when(gatewayA.process(any(GatewayPaymentRequest.class)))
                .thenAnswer(inv -> PaymentTestSupport.successResponse("GatewayA",
                        inv.getArgument(0, GatewayPaymentRequest.class).getPaymentId()));

        CreatePaymentRequest request = PaymentTestSupport.cardPaymentRequest("card-key-1");

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PaymentTestSupport.toJson(objectMapper, request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentId").isNotEmpty())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.gatewayUsed").value("GatewayA"));

        verify(gatewayA, times(1)).process(any(GatewayPaymentRequest.class));
    }

    @Test
    @DisplayName("TC-INT-002: Successful UPI payment routes to GatewayB")
    void shouldProcessSuccessfulUpiPayment() throws Exception {
        when(gatewayB.process(any(GatewayPaymentRequest.class)))
                .thenAnswer(inv -> PaymentTestSupport.successResponse("GatewayB",
                        inv.getArgument(0, GatewayPaymentRequest.class).getPaymentId()));

        CreatePaymentRequest request = PaymentTestSupport.upiPaymentRequest("upi-key-1");

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PaymentTestSupport.toJson(objectMapper, request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.gatewayUsed").value("GatewayB"));

        verify(gatewayB, times(1)).process(any(GatewayPaymentRequest.class));
    }

    @Test
    @DisplayName("TC-INT-003: Successful fetch payment by paymentId")
    void shouldFetchPaymentById() throws Exception {
        when(gatewayA.process(any(GatewayPaymentRequest.class)))
                .thenAnswer(inv -> PaymentTestSupport.successResponse("GatewayA",
                        inv.getArgument(0, GatewayPaymentRequest.class).getPaymentId()));

        CreatePaymentRequest request = PaymentTestSupport.cardPaymentRequest("fetch-key-1");

        MvcResult createResult = mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PaymentTestSupport.toJson(objectMapper, request)))
                .andExpect(status().isCreated())
                .andReturn();

        String paymentId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .get("paymentId").asText();

        mockMvc.perform(get("/payments/{paymentId}", paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId").value(paymentId))
                .andExpect(jsonPath("$.amount").value(1000))
                .andExpect(jsonPath("$.status").value("SUCCESS"));
    }

    @Test
    @DisplayName("TC-INT-004: Invalid amount returns 400")
    void shouldRejectInvalidAmount() throws Exception {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .idempotencyKey("invalid-amount")
                .amount(0L)
                .currency("INR")
                .paymentMethod(com.payments.orchestration.entity.PaymentMethod.CARD)
                .build();

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PaymentTestSupport.toJson(objectMapper, request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", notNullValue()));
    }

    @Test
    @DisplayName("TC-INT-005: Unsupported payment method returns 400")
    void shouldRejectUnsupportedPaymentMethod() throws Exception {
        CreatePaymentRequest request = PaymentTestSupport.unsupportedMethodRequest("netbank-key");

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PaymentTestSupport.toJson(objectMapper, request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers
                        .containsString("NET_BANKING")));
    }

    @Test
    @DisplayName("TC-INT-006: Gateway business failure returns 422")
    void shouldHandleGatewayBusinessFailure() throws Exception {
        when(gatewayA.process(any(GatewayPaymentRequest.class)))
                .thenThrow(PaymentTestSupport.businessFailure("GatewayA"));

        CreatePaymentRequest request = PaymentTestSupport.cardPaymentRequest("biz-fail-key");

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PaymentTestSupport.toJson(objectMapper, request)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("Payment Failed"));

        verify(gatewayA, times(1)).process(any(GatewayPaymentRequest.class));
    }

    @Test
    @DisplayName("TC-INT-007: Retry exhaustion on primary then failover success")
    void shouldFailoverAfterRetryExhaustion() throws Exception {
        when(gatewayA.process(any(GatewayPaymentRequest.class)))
                .thenThrow(PaymentTestSupport.technicalFailure("GatewayA"));
        when(gatewayB.process(any(GatewayPaymentRequest.class)))
                .thenAnswer(inv -> PaymentTestSupport.successResponse("GatewayB",
                        inv.getArgument(0, GatewayPaymentRequest.class).getPaymentId()));

        CreatePaymentRequest request = PaymentTestSupport.cardPaymentRequest("failover-key");

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PaymentTestSupport.toJson(objectMapper, request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.gatewayUsed").value("GatewayB"));

        verify(gatewayA, times(3)).process(any(GatewayPaymentRequest.class));
        verify(gatewayB, times(1)).process(any(GatewayPaymentRequest.class));
    }

    @Test
    @DisplayName("TC-INT-008: Retry exhaustion on primary and failover failure")
    void shouldFailWhenPrimaryAndFailoverExhaustRetries() throws Exception {
        when(gatewayA.process(any(GatewayPaymentRequest.class)))
                .thenThrow(PaymentTestSupport.technicalFailure("GatewayA"));
        when(gatewayB.process(any(GatewayPaymentRequest.class)))
                .thenThrow(PaymentTestSupport.technicalFailure("GatewayB"));

        CreatePaymentRequest request = PaymentTestSupport.cardPaymentRequest("total-fail-key");

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PaymentTestSupport.toJson(objectMapper, request)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("Payment Failed"));

        verify(gatewayA, times(3)).process(any(GatewayPaymentRequest.class));
        verify(gatewayB, times(3)).process(any(GatewayPaymentRequest.class));
    }

    @Test
    @DisplayName("TC-INT-009: Duplicate idempotency key returns same paymentId")
    void shouldReturnSameResponseForDuplicateIdempotencyKey() throws Exception {
        when(gatewayA.process(any(GatewayPaymentRequest.class)))
                .thenAnswer(inv -> PaymentTestSupport.successResponse("GatewayA",
                        inv.getArgument(0, GatewayPaymentRequest.class).getPaymentId()));

        CreatePaymentRequest request = PaymentTestSupport.cardPaymentRequest("dup-key-1");

        MvcResult first = mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PaymentTestSupport.toJson(objectMapper, request)))
                .andExpect(status().isCreated())
                .andReturn();

        String firstPaymentId = objectMapper.readTree(first.getResponse().getContentAsString())
                .get("paymentId").asText();

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PaymentTestSupport.toJson(objectMapper, request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentId").value(firstPaymentId))
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        verify(gatewayA, times(1)).process(any(GatewayPaymentRequest.class));
    }

    @Test
    @DisplayName("TC-INT-010: Fetch non-existent payment returns 404")
    void shouldReturn404ForUnknownPayment() throws Exception {
        mockMvc.perform(get("/payments/{paymentId}", "PAY-NOTFOUND"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not Found"));
    }
}
