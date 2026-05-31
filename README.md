# Payment Orchestration Layer

Java 17 + Spring Boot payment orchestration service with routing, retry, failover, idempotency, and status tracking.

## Architecture

```
Client
  → Controller Layer
  → Service Layer (Orchestration Engine)
  → Routing Engine
  → Provider Connectors (GatewayA / GatewayB)
  → Persistence Layer (H2 / PostgreSQL)
  → Idempotency Store (In-Memory / Redis)
```

```mermaid
flowchart LR
    Client --> Controller
    Controller --> PaymentService
    PaymentService --> Orchestrator
    Orchestrator --> RoutingEngine
    Orchestrator --> IdempotencyStore
    Orchestrator --> FailoverService
    FailoverService --> GatewayExecutionService
    GatewayExecutionService --> GatewayA
    GatewayExecutionService --> GatewayB
    Orchestrator --> Database[(H2 / PostgreSQL)]
```

## Features

| Feature | Implementation |
|---------|----------------|
| Create Payment | `POST /payments` |
| Fetch Payment | `GET /payments/{paymentId}` |
| Routing | CARD → GatewayA, UPI → GatewayB |
| Retry | Spring Retry, 3 attempts, exponential backoff |
| Failover | GatewayA ↔ GatewayB on transient failure |
| Idempotency | In-memory (default) or Redis |
| Status Tracking | INITIATED → PROCESSING → SUCCESS / FAILED |

## Tech Stack

- Java 17, Spring Boot 3.2, Spring Data JPA
- H2 (default) / PostgreSQL (prod profile)
- Redis (optional, prod profile)
- Maven, Lombok, SpringDoc OpenAPI

## Design Patterns

See [DESIGN_PATTERNS.md](DESIGN_PATTERNS.md) for a full summary of patterns used and extensibility guide.

See [RETRY_FAILOVER.md](RETRY_FAILOVER.md) for retry and failover sequence diagrams and flow descriptions.

See [IDEMPOTENCY.md](IDEMPOTENCY.md) for idempotency design, race condition handling, and Redis performance rationale.

See [TEST_CASES.md](TEST_CASES.md) for the complete test catalogue (Sanity / Regression / Integration).

## Quick Start

**Prerequisites:** Java 17+, Maven 3.8+

```bash
# Build and test
mvn clean install

# Run (uses H2 + in-memory idempotency — no external services needed)
mvn spring-boot:run
```

**Swagger UI:** http://localhost:8080/swagger-ui.html

**H2 Console:** http://localhost:8080/h2-console (JDBC URL: `jdbc:h2:mem:payments`, user: `sa`, no password)

## API Examples

### Create Payment

```bash
curl -X POST http://localhost:8080/payments \
  -H "Content-Type: application/json" \
  -d '{
    "idempotencyKey": "abc123",
    "amount": 1000,
    "currency": "INR",
    "paymentMethod": "CARD"
  }'
```

```json
{
  "paymentId": "PAY1A2B3C4D",
  "status": "SUCCESS",
  "gatewayUsed": "GatewayA"
}
```

### Fetch Payment

```bash
curl http://localhost:8080/payments/PAY1A2B3C4D
```

```json
{
  "paymentId": "PAY1A2B3C4D",
  "amount": 1000,
  "status": "SUCCESS"
}
```

## Profiles

| Profile | Database | Idempotency |
|---------|----------|-------------|
| default | H2 (in-memory) | In-memory |
| prod | PostgreSQL | Redis |

```bash
# Production profile (requires PostgreSQL + Redis running locally)
mvn spring-boot:run -Dspring-boot.run.profiles=prod
```

## Project Structure

```
src/main/java/com/payments/orchestration/
├── controller/       REST API
├── service/          Orchestration, retry, failover, idempotency
├── routing/          Routing engine (Strategy pattern)
├── gateway/          PaymentGateway interface + Factory
├── adapter/          GatewayA/B connectors (Adapter pattern)
├── idempotency/      Idempotency store implementations
├── repository/       JPA repositories
├── entity/           Payment, status history, failover attempts
├── dto/              Request/response objects
├── exception/        Custom exceptions + global handler
└── config/           OpenAPI, Redis, routing properties
```

## Design Patterns

- **Strategy** — `PaymentRoutingStrategy` for configurable routing rules
- **Factory** — `PaymentGatewayFactory` resolves connectors by name
- **Adapter** — `GatewayAConnector` / `GatewayBConnector` adapt external APIs
- **Singleton** — Spring-managed beans for all services and connectors

## Testing

```bash
mvn test
```

Tests cover routing, orchestration, retry, failover, and idempotency.

Coverage report: `target/site/jacoco/index.html`
