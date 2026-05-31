# Idempotency Design

This document explains how duplicate payment requests are prevented using Redis-backed idempotency, design decisions, and performance characteristics compared to database-only deduplication.

---

## Requirements Mapping

| Requirement | Implementation |
|-------------|----------------|
| Duplicate requests cannot create duplicate payments | Atomic processing lock + DB unique constraint on `idempotency_key` |
| Lookup before processing | `IdempotencyService.checkBeforeProcessing()` called first in orchestrator |
| Store paymentId against idempotency key | `CreatePaymentResponse` (includes `paymentId`) stored in Redis/memory |
| Reasonable TTL | Response cache: **24 hours**; processing lock: **5 minutes** |
| Concurrent duplicate handling | Redis `SET NX` / in-memory `putIfAbsent` + poll-and-wait |
| Performance vs DB-only | Sub-millisecond Redis GET vs indexed DB query under load |

---

## Architecture

```mermaid
flowchart TD
    A[POST /payments] --> B[PaymentOrchestratorService]
    B --> C{IdempotencyService.checkBeforeProcessing}
    C -->|CACHE_HIT| D[Return cached response]
    C -->|LOCK_ACQUIRED| E[Process payment]
    C -->|CONCURRENT_COMPLETED| D
    C -->|CONFLICT| F[409 Conflict]
    E --> G[Store response + paymentId in Redis]
    G --> D
```

### Storage keys (Redis)

| Key | Value | TTL |
|-----|-------|-----|
| `idempotency:response:{key}` | JSON `CreatePaymentResponse` with `paymentId` | 24 hours |
| `idempotency:lock:{key}` | `"PROCESSING"` | 5 minutes |

---

## Request Flow

### First request (cache miss)

```mermaid
sequenceDiagram
    participant C as Client
    participant O as Orchestrator
    participant I as IdempotencyService
    participant R as Redis
    participant DB as Database

    C->>O: POST payment (idempotencyKey=abc123)
    O->>I: checkBeforeProcessing(abc123)
    I->>R: GET idempotency:response:abc123
    R-->>I: null (miss)
    I->>R: SET NX idempotency:lock:abc123
    R-->>I: OK (lock acquired)
    I-->>O: LOCK_ACQUIRED

    O->>DB: create payment PAY123
    O->>O: process via gateway
    O->>I: storeResponse(abc123, {paymentId=PAY123, ...})
    I->>R: SET response + DEL lock
    O-->>C: 201 {paymentId: PAY123}
```

### Duplicate request (cache hit)

```mermaid
sequenceDiagram
    participant C as Client
    participant O as Orchestrator
    participant I as IdempotencyService
    participant R as Redis

    C->>O: POST payment (idempotencyKey=abc123)
    O->>I: checkBeforeProcessing(abc123)
    I->>R: GET idempotency:response:abc123
    R-->>I: {paymentId: PAY123, status: SUCCESS}
    I-->>O: CACHE_HIT
    Note over O: No gateway call, no DB insert
    O-->>C: 201 {paymentId: PAY123}
```

### Simultaneous duplicate requests (race condition)

```mermaid
sequenceDiagram
    participant C1 as Client A
    participant C2 as Client B
    participant I as IdempotencyService
    participant R as Redis
    participant O as Orchestrator

    par Concurrent arrival
        C1->>O: POST (key=abc123)
        C2->>O: POST (key=abc123)
    end

    O->>I: checkBeforeProcessing (Client A)
    I->>R: SET NX lock
    R-->>I: OK
    I-->>O: LOCK_ACQUIRED → processes payment

    O->>I: checkBeforeProcessing (Client B)
    I->>R: SET NX lock
    R-->>I: FAIL (lock held)
    I->>I: poll GET response (100ms intervals)
    Note over I: waits for Client A to finish

    O->>I: storeResponse (Client A completes)
    I->>R: SET response, DEL lock

    I->>R: GET response (Client B poll)
    R-->>I: {paymentId: PAY123}
    I-->>O: CONCURRENT_COMPLETED
    O-->>C2: 201 {paymentId: PAY123}
```

---

## Design Decisions

### 1. Two-layer deduplication

**Redis (fast path)** — sub-millisecond lookup before any DB or gateway work.

**Database (safety net)** — unique constraint on `payments.idempotency_key` prevents duplicate rows if Redis is unavailable or TTL expired.

### 2. Separate lock and response keys

Processing locks have a **short TTL (5 min)** so a crashed worker does not block the key forever. Completed responses have a **long TTL (24 h)** so clients can safely retry within a business day.

### 3. Double-check after lock acquisition

After acquiring the lock, the service re-reads the cache. This closes the tiny window where another instance stored the response between the first GET and SET NX.

### 4. Poll-and-wait for concurrent requests

Rather than returning 409 immediately, the second request **waits up to 2 seconds** (20 × 100ms) for the in-flight request to complete, then returns the same response. This gives clients a seamless idempotent experience.

If the wait times out → **409 Conflict** with message to retry shortly.

### 5. Store paymentId in every cached response

The cached value is a full `CreatePaymentResponse`:

```json
{
  "paymentId": "PAY1A2B3C4D",
  "status": "SUCCESS",
  "gatewayUsed": "GatewayA"
}
```

This ensures duplicate requests return the **exact same payment identifier**, not a newly generated one.

### 6. Lock release on all outcomes

| Outcome | Action |
|---------|--------|
| Success | `put()` stores response + deletes lock |
| Business failure | `put()` stores FAILED response + deletes lock |
| Orchestration failure | `put()` stores FAILED response + deletes lock |
| Unhandled exception | `releaseProcessingLock()` in catch block |

---

## Redis vs Database-Only Idempotency

| Aspect | Redis | Database only |
|--------|-------|---------------|
| **Lookup latency** | ~0.1–1 ms (in-memory) | ~5–20 ms (disk I/O + connection pool) |
| **Load on primary DB** | Zero for cache hits | Every request hits DB |
| **Concurrent safety** | Atomic `SET NX` built-in | Requires `SELECT FOR UPDATE` or unique constraint + exception handling |
| **TTL / expiry** | Native key expiry | Manual cleanup job or timestamp queries |
| **Durability** | Ephemeral (acceptable for idempotency window) | Fully durable |
| **Failure mode** | Falls back to DB unique constraint | Single point of deduplication |

### Why Redis improves performance

1. **Cache hits skip the entire payment pipeline** — no DB insert, no gateway call, no status tracking. At 1000 duplicate retries/sec, Redis serves all of them from memory.

2. **O(1) key lookup** vs indexed SQL query with connection pool contention.

3. **Atomic lock in one round trip** (`SET NX`) vs transactional row lock in PostgreSQL.

4. **Horizontal scaling** — multiple app instances share one Redis cluster for consistent idempotency state.

### When DB-only is sufficient

- Very low traffic (< 10 req/s)
- Single application instance
- No Redis infrastructure

This project uses **Redis in production** (`application-prod.yml`) and **in-memory for local dev** — same interface, identical behaviour.

---

## Configuration

```yaml
payment:
  idempotency:
    store: redis          # or memory for local dev
    ttl-hours: 24         # completed response cache TTL
    processing-lock-ttl-minutes: 5   # in-flight lock TTL
    wait-max-attempts: 20            # poll attempts for concurrent dupes
    wait-interval-ms: 100            # 20 × 100ms = 2s max wait
```

---

## Key Classes

| Class | Role |
|-------|------|
| `IdempotencyService` | Orchestrates check → lock → wait → store |
| `IdempotencyStore` | Pluggable storage (Redis / in-memory) |
| `RedisIdempotencyStore` | Redis SET NX locks + JSON response cache |
| `InMemoryIdempotencyStore` | `ConcurrentHashMap` for local dev |
| `IdempotencyCheckResult` | CACHE_HIT / LOCK_ACQUIRED / CONCURRENT_COMPLETED |
| `PaymentOrchestratorService` | Calls idempotency check before any processing |

---

## Defense in Depth

```
Layer 1: Redis cache hit        → return immediately
Layer 2: Redis processing lock  → only one worker processes
Layer 3: DB idempotency lookup  → backfill cache if Redis missed
Layer 4: DB unique constraint   → reject duplicate insert
```

Four independent mechanisms ensure duplicate requests **never create duplicate charges**.
