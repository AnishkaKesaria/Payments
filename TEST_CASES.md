# Payment Orchestration Layer — Test Cases

**Project:** Payment Orchestration Layer  
**Version:** 1.0.0  
**Tech Stack:** Java 17, Spring Boot 3.2, JUnit 5, Mockito, MockMvc  
**Prepared for:** Submission / QA Sign-off  

---

## 1. Document Purpose

This document catalogues the complete test suite for the Payment Orchestration Layer. Each test case is classified as **Sanity**, **Regression**, or **Integration** and mapped to an automated test class and method.

---

## 2. Test Classification Definitions

| Classification | Purpose | Scope | When to Run |
|----------------|---------|-------|-------------|
| **Sanity** | Verify critical paths work after a build or deployment | Service layer, mocked dependencies | Every build, pre-merge |
| **Regression** | Ensure previously fixed defects and core logic remain stable | Unit tests for routing, retry, failover, idempotency | Every release, after bug fixes |
| **Integration** | Validate end-to-end behaviour through HTTP, DB, and orchestration | Full Spring context + MockMvc + H2 | Nightly, pre-release |

---

## 3. Test Environment

| Component | Configuration |
|-----------|---------------|
| Database | H2 in-memory (`application-test.yml`) |
| Idempotency | In-memory store |
| Gateways | Mock `PaymentGateway` beans via `IntegrationTestGatewayConfig` (test profile) |
| Retry delay | 1 ms (test profile) |
| Execution | `mvn test` |

---

## 4. Positive Test Cases

### 4.1 Successful CARD Payment

| Field | Detail |
|-------|--------|
| **Test Case ID** | TC-SAN-001, TC-INT-001 |
| **Classification** | Sanity, Integration |
| **Description** | Create a CARD payment; verify routing to GatewayA and SUCCESS response |
| **Preconditions** | GatewayA returns success |
| **Input** | `POST /payments` — `{ idempotencyKey, amount: 1000, currency: "INR", paymentMethod: "CARD" }` |
| **Expected Result** | HTTP 201, `{ status: "SUCCESS", gatewayUsed: "GatewayA", paymentId: <generated> }` |
| **Automated Test** | `PaymentSanityTest.cardPaymentSanity`, `PaymentApiIntegrationTest.shouldProcessSuccessfulCardPayment` |

### 4.2 Successful UPI Payment

| Field | Detail |
|-------|--------|
| **Test Case ID** | TC-SAN-002, TC-INT-002 |
| **Classification** | Sanity, Integration |
| **Description** | Create a UPI payment; verify routing to GatewayB and SUCCESS response |
| **Preconditions** | GatewayB returns success |
| **Input** | `POST /payments` — `{ paymentMethod: "UPI", amount: 2500, ... }` |
| **Expected Result** | HTTP 201, `{ status: "SUCCESS", gatewayUsed: "GatewayB" }` |
| **Automated Test** | `PaymentSanityTest.upiPaymentSanity`, `PaymentApiIntegrationTest.shouldProcessSuccessfulUpiPayment` |

### 4.3 Successful Fetch Payment

| Field | Detail |
|-------|--------|
| **Test Case ID** | TC-INT-003 |
| **Classification** | Integration |
| **Description** | Create a payment, then fetch by paymentId |
| **Preconditions** | Payment created successfully |
| **Input** | `GET /payments/{paymentId}` |
| **Expected Result** | HTTP 200, `{ paymentId, amount, status: "SUCCESS" }` |
| **Automated Test** | `PaymentApiIntegrationTest.shouldFetchPaymentById` |

---

## 5. Negative Test Cases

### 5.1 Invalid Amount

| Field | Detail |
|-------|--------|
| **Test Case ID** | TC-INT-004 |
| **Classification** | Integration |
| **Description** | Reject payment when amount is zero |
| **Input** | `POST /payments` — `{ amount: 0, ... }` |
| **Expected Result** | HTTP 400, validation error message |
| **Automated Test** | `PaymentApiIntegrationTest.shouldRejectInvalidAmount` |

### 5.2 Unsupported Payment Method

| Field | Detail |
|-------|--------|
| **Test Case ID** | TC-REG-003, TC-INT-005 |
| **Classification** | Regression, Integration |
| **Description** | Reject NET_BANKING when no routing rule is configured |
| **Input** | `POST /payments` — `{ paymentMethod: "NET_BANKING", ... }` |
| **Expected Result** | HTTP 400, message contains `NET_BANKING` |
| **Automated Test** | `PaymentRegressionTest.unsupportedMethodRegression`, `PaymentApiIntegrationTest.shouldRejectUnsupportedPaymentMethod` |

### 5.3 Gateway Business Failure

| Field | Detail |
|-------|--------|
| **Test Case ID** | TC-REG-004, TC-INT-006 |
| **Classification** | Regression, Integration |
| **Description** | Gateway permanently declines payment; no retry, no failover |
| **Preconditions** | GatewayA throws `GatewayBusinessException` |
| **Expected Result** | HTTP 422, single gateway invocation, payment status FAILED in DB |
| **Automated Test** | `PaymentRegressionTest.businessFailureNotRetried`, `PaymentApiIntegrationTest.shouldHandleGatewayBusinessFailure` |

### 5.4 Retry Exhaustion

| Field | Detail |
|-------|--------|
| **Test Case ID** | TC-REG-005, TC-INT-007 |
| **Classification** | Regression, Integration |
| **Description** | Primary gateway fails 3 times with technical errors, then failover succeeds |
| **Preconditions** | GatewayA: 3× technical failure; GatewayB: success |
| **Expected Result** | HTTP 201, `gatewayUsed: "GatewayB"`, GatewayA invoked 3 times |
| **Automated Test** | `PaymentRegressionTest.technicalFailureRetriedThreeTimes`, `PaymentApiIntegrationTest.shouldFailoverAfterRetryExhaustion` |

### 5.5 Failover Failure

| Field | Detail |
|-------|--------|
| **Test Case ID** | TC-REG-006, TC-REG-007, TC-INT-008 |
| **Classification** | Regression, Integration |
| **Description** | Both primary and failover gateways exhaust all retries |
| **Preconditions** | GatewayA: 3× failure; GatewayB: 3× failure |
| **Expected Result** | HTTP 422, failover attempt persisted, payment status FAILED |
| **Automated Test** | `PaymentRegressionTest.bothGatewaysExhausted`, `PaymentApiIntegrationTest.shouldFailWhenPrimaryAndFailoverExhaustRetries` |

### 5.6 Duplicate Idempotency Key

| Field | Detail |
|-------|--------|
| **Test Case ID** | TC-SAN-003, TC-REG-008, TC-INT-009 |
| **Classification** | Sanity, Regression, Integration |
| **Description** | Second request with same idempotency key returns identical paymentId |
| **Preconditions** | First request completed successfully |
| **Input** | Two identical `POST /payments` with same `idempotencyKey` |
| **Expected Result** | Same `paymentId`, gateway invoked only once |
| **Automated Test** | `PaymentSanityTest.idempotencyCacheHitSanity`, `PaymentRegressionTest.duplicateIdempotencyKeyRegression`, `PaymentApiIntegrationTest.shouldReturnSameResponseForDuplicateIdempotencyKey` |

### 5.7 Payment Not Found

| Field | Detail |
|-------|--------|
| **Test Case ID** | TC-INT-010 |
| **Classification** | Integration |
| **Description** | Fetch unknown paymentId |
| **Input** | `GET /payments/PAY-NOTFOUND` |
| **Expected Result** | HTTP 404 |
| **Automated Test** | `PaymentApiIntegrationTest.shouldReturn404ForUnknownPayment` |

---

## 6. Complete Test Inventory

### 6.1 Sanity Tests (`@Tag("sanity")`)

| ID | Test Method | Scenario |
|----|-------------|----------|
| TC-SAN-001 | `PaymentSanityTest.cardPaymentSanity` | CARD → GatewayA success |
| TC-SAN-002 | `PaymentSanityTest.upiPaymentSanity` | UPI → GatewayB success |
| TC-SAN-003 | `PaymentSanityTest.idempotencyCacheHitSanity` | Cache hit skips processing |

### 6.2 Regression Tests (`@Tag("regression")`)

| ID | Test Method | Scenario |
|----|-------------|----------|
| TC-REG-001 | `PaymentRegressionTest.cardRoutesToGatewayA` | Routing: CARD → GatewayA |
| TC-REG-002 | `PaymentRegressionTest.upiRoutesToGatewayB` | Routing: UPI → GatewayB |
| TC-REG-003 | `PaymentRegressionTest.unsupportedMethodRegression` | NET_BANKING rejected |
| TC-REG-004 | `PaymentRegressionTest.businessFailureNotRetried` | No retry on business failure |
| TC-REG-005 | `PaymentRegressionTest.technicalFailureRetriedThreeTimes` | 3 retries on technical failure |
| TC-REG-006 | `PaymentRegressionTest.failoverAfterPrimaryExhaustion` | Failover after retry exhaustion |
| TC-REG-007 | `PaymentRegressionTest.bothGatewaysExhausted` | Total failure both gateways |
| TC-REG-008 | `PaymentRegressionTest.duplicateIdempotencyKeyRegression` | Cached paymentId returned |

### 6.3 Integration Tests (`@Tag("integration")`)

| ID | Test Method | Scenario |
|----|-------------|----------|
| TC-INT-001 | `PaymentApiIntegrationTest.shouldProcessSuccessfulCardPayment` | End-to-end CARD payment |
| TC-INT-002 | `PaymentApiIntegrationTest.shouldProcessSuccessfulUpiPayment` | End-to-end UPI payment |
| TC-INT-003 | `PaymentApiIntegrationTest.shouldFetchPaymentById` | Create + fetch payment |
| TC-INT-004 | `PaymentApiIntegrationTest.shouldRejectInvalidAmount` | Invalid amount validation |
| TC-INT-005 | `PaymentApiIntegrationTest.shouldRejectUnsupportedPaymentMethod` | Unsupported method |
| TC-INT-006 | `PaymentApiIntegrationTest.shouldHandleGatewayBusinessFailure` | Gateway decline |
| TC-INT-007 | `PaymentApiIntegrationTest.shouldFailoverAfterRetryExhaustion` | Retry + failover success |
| TC-INT-008 | `PaymentApiIntegrationTest.shouldFailWhenPrimaryAndFailoverExhaustRetries` | Total gateway failure |
| TC-INT-009 | `PaymentApiIntegrationTest.shouldReturnSameResponseForDuplicateIdempotencyKey` | Duplicate idempotency |
| TC-INT-010 | `PaymentApiIntegrationTest.shouldReturn404ForUnknownPayment` | Payment not found |

### 6.4 Supporting Unit Tests (Regression coverage)

| Package | Test Class | Coverage Area |
|---------|------------|---------------|
| `routing` | `RoutingEngineTest` | Routing rules |
| `service` | `GatewayExecutionServiceRetryTest` | Retry backoff |
| `service` | `FailoverServiceTest` | Failover logic |
| `service` | `IdempotencyServiceTest` | Idempotency check/lock/wait |
| `service` | `PaymentOrchestratorServiceTest` | Orchestration flow |
| `service` | `PaymentOrchestratorIdempotencyTest` | Orchestrator idempotency |
| `idempotency` | `InMemoryIdempotencyStoreTest` | Lock + concurrency |
| `idempotency` | `RedisIdempotencyStoreTest` | Redis SET NX + TTL |
| `gateway` | `PaymentGatewayFactoryTest` | Factory + failover config |
| `adapter` | `GatewayConnectorTest` | Gateway simulation |

---

## 7. Test Execution

### Run all tests
```bash
mvn clean test
```

### Run by classification (JUnit tags)
```bash
# Sanity only
mvn test -Dgroups=sanity

# Regression only
mvn test -Dgroups=regression

# Integration only
mvn test -Dgroups=integration
```

### Generate coverage report
```bash
mvn clean test
open target/site/jacoco/index.html
```

---

## 8. Test Coverage Matrix

| Requirement | Sanity | Regression | Integration |
|-------------|:------:|:----------:|:-----------:|
| Successful CARD payment | ✅ | ✅ | ✅ |
| Successful UPI payment | ✅ | ✅ | ✅ |
| Successful fetch payment | — | — | ✅ |
| Invalid amount | — | — | ✅ |
| Unsupported payment method | — | ✅ | ✅ |
| Gateway business failure | — | ✅ | ✅ |
| Retry exhaustion | — | ✅ | ✅ |
| Failover failure | — | ✅ | ✅ |
| Duplicate idempotency key | ✅ | ✅ | ✅ |
| Payment not found | — | — | ✅ |

---

## 9. Traceability

```mermaid
flowchart LR
    subgraph Positive
        P1[CARD Payment] --> SAN1[TC-SAN-001]
        P1 --> INT1[TC-INT-001]
        P2[UPI Payment] --> SAN2[TC-SAN-002]
        P2 --> INT2[TC-INT-002]
        P3[Fetch Payment] --> INT3[TC-INT-003]
    end
    subgraph Negative
        N1[Invalid Amount] --> INT4[TC-INT-004]
        N2[Unsupported Method] --> REG3[TC-REG-003]
        N3[Gateway Failure] --> REG4[TC-REG-004]
        N4[Retry Exhaustion] --> REG5[TC-REG-005]
        N5[Failover Failure] --> REG7[TC-REG-007]
        N6[Duplicate Key] --> SAN3[TC-SAN-003]
    end
```

---

## 10. Sign-off Checklist

| Item | Status |
|------|--------|
| All sanity tests pass | ☐ |
| All regression tests pass | ☐ |
| All integration tests pass | ☐ |
| JaCoCo coverage report generated | ☐ |
| No critical defects open | ☐ |
| TEST_CASES.md reviewed | ☐ |

**Total automated test cases:** 21 classified scenarios + 68 supporting unit tests = **89 tests** (all passing)

---

*Document generated for Payment Orchestration Layer v1.0.0*
