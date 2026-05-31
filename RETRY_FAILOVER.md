# Retry and Failover Behavior

This document describes how the Payment Orchestration Layer handles gateway retries, failover, status consistency, and provider persistence.

---

## Overview

| Concern | Implementation |
|---------|----------------|
| Retry scope | Technical failures only (`TemporaryGatewayException`) |
| No retry | Business failures (`GatewayBusinessException`) |
| Backoff | Exponential: 100ms → 200ms → 400ms |
| Max attempts | 3 per gateway |
| Retry logging | Structured INFO/WARN logs per attempt |
| Failover trigger | Primary gateway retries exhausted |
| Provider persistence | `payments.gateway_used` stores the gateway that ultimately processed the payment |
| Status consistency | `INITIATED → PROCESSING → SUCCESS \| FAILED` with history audit |

---

## Retry Flow

### Sequence Diagram — Success After Retry

```mermaid
sequenceDiagram
    participant O as Orchestrator
    participant F as FailoverService
    participant G as GatewayExecutionService
    participant P as GatewayA

    O->>F: executeWithFailover(GatewayA, request)
    F->>G: execute(GatewayA, request)

    G->>P: process() — attempt 1/3
    P-->>G: TemporaryGatewayException (timeout)
    Note over G: LOG: Technical failure attempt=1/3<br/>LOG: Backoff waitingMs=100

    G->>G: sleep(100ms)
    G->>P: process() — attempt 2/3
    P-->>G: TemporaryGatewayException (timeout)
    Note over G: LOG: Technical failure attempt=2/3<br/>LOG: Backoff waitingMs=200

    G->>G: sleep(200ms)
    G->>P: process() — attempt 3/3
    P-->>G: GatewayPaymentResponse (success)
    Note over G: LOG: Success after retry attempt=3/3

    G-->>F: GatewayExecutionResult(attempts=3, succeededOnRetry=true)
    F-->>O: FailoverExecutionResult(processingGateway=GatewayA, failedOver=false)
    O->>O: markSuccess(gatewayUsed=GatewayA)
    O->>O: status → SUCCESS
```

### Sequence Diagram — Business Failure (No Retry)

```mermaid
sequenceDiagram
    participant O as Orchestrator
    participant F as FailoverService
    participant G as GatewayExecutionService
    participant P as GatewayA

    O->>F: executeWithFailover(GatewayA, request)
    F->>G: execute(GatewayA, request)
    G->>P: process() — attempt 1/3
    P-->>G: GatewayBusinessException (declined)
    Note over G: LOG: Business failure — no retry

    G-->>F: throw GatewayBusinessException
    Note over F: LOG: Business failure — no failover
    F-->>O: throw GatewayBusinessException

    O->>O: markFailed(gatewayUsed=GatewayA)
    O->>O: status → FAILED
```

### Retry Rules

```
For each attempt (1 to 3):
  ├── Success          → return GatewayExecutionResult
  ├── Business failure → throw immediately (no retry, no failover from primary)
  └── Technical failure
        ├── attempt < 3 → log + exponential backoff + retry
        └── attempt = 3 → log "Retries exhausted" + throw (triggers failover)
```

### Exponential Backoff

| Attempt | Action on failure | Wait before next |
|---------|-------------------|------------------|
| 1 | Log + retry | 100 ms |
| 2 | Log + retry | 200 ms |
| 3 | Log + exhaust | — (failover or final failure) |

Configured in `application.yml`:

```yaml
payment:
  retry:
    max-attempts: 3
    initial-delay-ms: 100
    multiplier: 2.0
```

---

## Failover Flow

### Sequence Diagram — Failover After Retry Exhaustion

```mermaid
sequenceDiagram
    participant O as Orchestrator
    participant F as FailoverService
    participant G as GatewayExecutionService
    participant A as GatewayA
    participant B as GatewayB
    participant DB as Database

    O->>F: executeWithFailover(GatewayA, request)
    F->>G: execute(GatewayA, request)

    loop 3 attempts
        G->>A: process()
        A-->>G: TemporaryGatewayException
    end
    Note over G: LOG: Retries exhausted — eligible for failover
    G-->>F: throw TemporaryGatewayException

    Note over F: LOG: Primary retries exhausted — initiating failover
    F->>F: resolve failover: GatewayA → GatewayB
    F->>G: execute(GatewayB, request)
    G->>B: process() — attempt 1/3
    B-->>G: GatewayPaymentResponse (success)

    G-->>F: GatewayExecutionResult(gateway=GatewayB)
    F->>DB: persist failover_attempt (primary=GatewayA, failover=GatewayB, success=true)
    Note over F: LOG: Failover succeeded processingGateway=GatewayB

    F-->>O: FailoverExecutionResult(processingGateway=GatewayB, failedOver=true)
    O->>DB: markSuccess(gatewayUsed=GatewayB)
    O->>DB: status history → SUCCESS
```

### Sequence Diagram — Both Gateways Fail

```mermaid
sequenceDiagram
    participant O as Orchestrator
    participant F as FailoverService
    participant G as GatewayExecutionService
    participant A as GatewayA
    participant B as GatewayB
    participant DB as Database

    F->>G: execute(GatewayA) → 3 technical failures
    G-->>F: TemporaryGatewayException
    F->>G: execute(GatewayB) → 3 technical failures
    G-->>F: TemporaryGatewayException

    F->>DB: persist failover_attempt (success=false)
    F-->>O: throw PaymentProcessingException

    O->>DB: markFailed(gatewayUsed=GatewayA)
    O->>DB: status history → FAILED
```

### Failover Rules

```
Primary gateway (with retry):
  ├── Success           → return (processingGateway = primary)
  ├── Business failure  → throw (no failover)
  └── Retries exhausted → failover gateway (with its own retry cycle)

Failover gateway (with retry):
  ├── Success           → persist failover_attempt + return (processingGateway = failover)
  ├── Business failure  → persist failover_attempt + throw
  └── Retries exhausted → persist failover_attempt + throw PaymentProcessingException
```

Failover mappings are config-driven:

```yaml
payment:
  failover:
    alternates:
      GatewayA: GatewayB
      GatewayB: GatewayA
```

---

## Payment Status Consistency

Status transitions are strictly ordered and always recorded:

```
INITIATED  →  payment created in DB
PROCESSING →  before gateway invocation begins
SUCCESS    →  gateway returned success; gateway_used persisted
FAILED     →  business decline or total exhaustion; gateway_used persisted
```

Each transition is written to `payment_status_history` for audit.

The `payments.gateway_used` column always reflects the gateway that **ultimately processed or last attempted** the payment:

| Scenario | gateway_used |
|----------|-------------|
| Primary success | GatewayA |
| Failover success | GatewayB |
| Business decline on primary | GatewayA |
| Business decline on failover | GatewayB |
| Both gateways exhausted | GatewayA (primary) |

---

## Log Examples

```
INFO  Gateway invocation: paymentId=PAY123 gateway=GatewayA attempt=1/3
WARN  Technical failure — retry eligible: paymentId=PAY123 gateway=GatewayA attempt=1/3 reason=GatewayA timeout
INFO  Exponential backoff: paymentId=PAY123 gateway=GatewayA waitingMs=100 nextAttempt=2/3
INFO  Gateway invocation: paymentId=PAY123 gateway=GatewayA attempt=2/3
ERROR Retries exhausted: paymentId=PAY123 gateway=GatewayA totalAttempts=3 — eligible for failover
WARN  Primary gateway retries exhausted — initiating failover: paymentId=PAY123 primary=GatewayA
WARN  Failover triggered: paymentId=PAY123 GatewayA -> GatewayB reason=GatewayA timeout
INFO  Gateway invocation: paymentId=PAY123 gateway=GatewayB attempt=1/3
INFO  Failover succeeded: paymentId=PAY123 primary=GatewayA processingGateway=GatewayB attempts=1
INFO  Payment completed: paymentId=PAY123 processingGateway=GatewayB failedOver=true
```

---

## Key Classes

| Class | Responsibility |
|-------|----------------|
| `GatewayExecutionService` | Retry loop with exponential backoff; technical vs business classification |
| `FailoverService` | Primary execution + automatic failover on retry exhaustion |
| `PaymentOrchestratorService` | Status lifecycle + persist ultimate processing gateway |
| `FailoverAttempt` (entity) | Audit record of each failover event |
| `PaymentStatusHistory` (entity) | Audit record of each status transition |

---

## End-to-End Flow Description

### Happy path (primary gateway, first attempt)

1. Orchestrator sets status to `PROCESSING`
2. FailoverService invokes GatewayExecutionService on the routed primary gateway
3. Gateway succeeds on attempt 1
4. Orchestrator persists `gateway_used = primary`, status `SUCCESS`

### Retry path (technical failure, eventual success)

1. Gateway throws `TemporaryGatewayException` on attempts 1 and 2
2. Each failure is logged with attempt number; exponential backoff is applied (100ms, 200ms)
3. Attempt 3 succeeds — logged as "success after retry"
4. No failover occurs; `gateway_used = primary`

### Failover path (retries exhausted on primary)

1. All 3 attempts on primary fail with technical errors — logged as "retries exhausted"
2. FailoverService resolves alternate from config (`GatewayA → GatewayB`)
3. Failover gateway runs its own 3-attempt retry cycle
4. On success: failover attempt persisted, `gateway_used = failover gateway`
5. Status transitions to `SUCCESS` with full history

### Business decline (no retry, no failover)

1. Gateway throws `GatewayBusinessException` on attempt 1
2. Logged as "business failure — no retry"
3. FailoverService does not failover
4. Orchestrator marks `FAILED`, persists `gateway_used` from exception

