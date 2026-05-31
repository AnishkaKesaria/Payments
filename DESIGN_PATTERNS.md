# Design Patterns

This document summarises the design patterns used in the Payment Orchestration Layer and explains why each was selected.

---

## 1. Strategy Pattern — Payment Routing

**Where:** `PaymentRoutingStrategy` → `ConfigurableRoutingStrategy` → `RoutingEngine`

**Why selected:**
- Payment routing rules vary by business needs (payment method, region, amount tier).
- The Strategy pattern lets us swap routing logic without modifying the orchestrator or controller.
- New routing algorithms (e.g. load-balanced, cost-optimised) are added as new `@Component` implementations of `PaymentRoutingStrategy`.

**Extensibility:**
```yaml
# Add a new provider with zero Java changes to RoutingEngine
payment:
  routing:
    rules:
      CARD: GatewayA
      UPI: GatewayB
      NET_BANKING: GatewayC   # new provider
```

---

## 2. Adapter Pattern — Gateway Connectors

**Where:** `PaymentGateway` (target) ← `AbstractSimulatedGatewayConnector` ← `GatewayAConnector` / `GatewayBConnector`

**Why selected:**
- External payment providers expose different APIs (REST, SOAP, SDK).
- The Adapter pattern normalises all providers behind a single `PaymentGateway` interface.
- `AbstractSimulatedGatewayConnector` eliminates duplication — each connector only defines provider-specific metadata (name, messages).

**Extensibility — add GatewayC in 3 steps:**
1. Create `GatewayCConnector extends AbstractSimulatedGatewayConnector`
2. Add routing rule in `application.yml`
3. Add failover mapping in `application.yml`

No changes to orchestrator, factory, or controller.

---

## 3. Factory Pattern — Gateway Creation

**Where:** `PaymentGatewayFactory`

**Why selected:**
- The orchestrator should not know about concrete connector classes.
- Spring auto-discovers all `PaymentGateway` beans at startup and indexes them by name.
- Failover targets are config-driven via `PaymentFailoverProperties`, not hardcoded.

**Extensibility:**
```yaml
payment:
  failover:
    alternates:
      GatewayA: GatewayB
      GatewayC: GatewayA   # new failover path
```

---

## 4. Facade Pattern — Service Layer

**Where:** `PaymentService` → `PaymentOrchestratorService`

**Why selected:**
- Controllers stay thin — they only handle HTTP mapping.
- `PaymentService` provides a simple API; `PaymentOrchestratorService` coordinates routing, retry, failover, persistence, and idempotency internally.

---

## 5. Template Method Pattern — Gateway Simulation

**Where:** `AbstractSimulatedGatewayConnector.process()`

**Why selected:**
- GatewayA and GatewayB shared 95% identical simulation logic.
- The template method defines the algorithm skeleton; subclasses override metadata hooks (`gatewayName()`, `declineMessage()`, `successMessage()`).

---

## 6. Strategy Pattern — Idempotency Storage

**Where:** `IdempotencyStore` → `InMemoryIdempotencyStore` / `RedisIdempotencyStore`

**Why selected:**
- Local development uses in-memory storage; production uses Redis.
- Selected via `payment.idempotency.store` property — no code changes between environments.

---

## 7. Singleton Pattern — Spring Beans

**Where:** All `@Component`, `@Service`, `@Repository` beans

**Why selected:**
- Gateways, routing engine, and services are stateless singletons managed by the Spring container.
- Ensures a single shared instance per application context.

---

## Exception Hierarchy

```
PaymentOrchestrationException (abstract root)
├── PaymentClientException (4xx — invalid input, not found)
│   ├── PaymentNotFoundException
│   └── InvalidPaymentMethodException
├── PaymentGatewayException (gateway provider errors)
│   ├── TemporaryGatewayException (retryable / failover-eligible)
│   └── GatewayBusinessException (permanent decline)
└── PaymentProcessingException (orchestration failures)
    ├── UnknownGatewayException
    └── FailoverNotConfiguredException
```

**Why:** A typed hierarchy enables precise HTTP mapping, selective retry/failover, and clear separation between client, gateway, and orchestration errors.

---

## Architecture Summary

```
Client
  → Controller (HTTP only)
  → PaymentService (Facade)
  → PaymentOrchestratorService (Orchestration Engine)
      → RoutingEngine (Strategy)
      → FailoverService → GatewayExecutionService (Retry)
          → PaymentGatewayFactory (Factory)
              → GatewayA/B Connectors (Adapter)
      → IdempotencyService (Strategy — store)
      → PaymentPersistenceService (Repository)
```

---

## Adding a New Provider — Checklist

| Step | Action | Code change? |
|------|--------|-------------|
| 1 | Create `GatewayXConnector extends AbstractSimulatedGatewayConnector` | New class only |
| 2 | Add `@Component` — auto-registered in factory | Annotation only |
| 3 | Add routing rule: `PAYMENT_METHOD: GatewayX` | YAML only |
| 4 | Add failover: `GatewayX: GatewayY` | YAML only |
| 5 | (Optional) Add integration test | Test only |

**Zero changes required** to: Controller, Orchestrator, RoutingEngine, Factory, FailoverService.
