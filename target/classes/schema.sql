CREATE TABLE IF NOT EXISTS payments (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_id      VARCHAR(50)  NOT NULL UNIQUE,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    amount          BIGINT       NOT NULL,
    currency        VARCHAR(10)  NOT NULL,
    payment_method  VARCHAR(30)  NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    gateway_used    VARCHAR(50),
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS payment_status_history (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_id VARCHAR(50) NOT NULL,
    status     VARCHAR(20) NOT NULL,
    created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_payment_status_history_payment
        FOREIGN KEY (payment_id) REFERENCES payments (payment_id)
);

CREATE TABLE IF NOT EXISTS failover_attempts (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_id        VARCHAR(50) NOT NULL,
    primary_gateway   VARCHAR(50) NOT NULL,
    failover_gateway  VARCHAR(50) NOT NULL,
    reason            VARCHAR(500),
    success           BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_failover_attempts_payment
        FOREIGN KEY (payment_id) REFERENCES payments (payment_id)
);

CREATE INDEX IF NOT EXISTS idx_payments_payment_id ON payments (payment_id);
CREATE INDEX IF NOT EXISTS idx_payments_idempotency_key ON payments (idempotency_key);
CREATE INDEX IF NOT EXISTS idx_failover_payment_id ON failover_attempts (payment_id);
