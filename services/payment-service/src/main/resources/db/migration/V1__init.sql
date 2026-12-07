CREATE TABLE payments (
    id CHAR(36) NOT NULL,
    order_id CHAR(36) NOT NULL,
    user_id CHAR(36) NOT NULL,
    amount DECIMAL(12, 2) NOT NULL,
    currency VARCHAR(10) NOT NULL DEFAULT 'VND',
    provider_code VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    provider_ref VARCHAR(128) NULL,
    txn_ref VARCHAR(64) NOT NULL,
    payment_url TEXT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT pk_payments PRIMARY KEY (id),
    CONSTRAINT uq_payments_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT uq_payments_provider_ref UNIQUE (provider_ref),
    CONSTRAINT uq_payments_txn_ref UNIQUE (txn_ref)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_payments_order_id ON payments (order_id);
CREATE INDEX idx_payments_user_id ON payments (user_id);
CREATE INDEX idx_payments_status ON payments (status);

CREATE TABLE payment_attempts (
    id CHAR(36) NOT NULL,
    payment_id CHAR(36) NOT NULL,
    provider_code VARCHAR(32) NOT NULL,
    attempt_no INT NOT NULL,
    status VARCHAR(32) NOT NULL,
    request_url TEXT NULL,
    response_code VARCHAR(32) NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT pk_payment_attempts PRIMARY KEY (id),
    CONSTRAINT fk_payment_attempts_payment FOREIGN KEY (payment_id) REFERENCES payments (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_payment_attempts_payment_id ON payment_attempts (payment_id);

CREATE TABLE provider_callback_logs (
    id CHAR(36) NOT NULL,
    payment_id CHAR(36) NULL,
    provider_code VARCHAR(32) NOT NULL,
    callback_type VARCHAR(32) NOT NULL,
    raw_params_json TEXT NOT NULL,
    signature_valid BOOLEAN NOT NULL,
    processed_status VARCHAR(64) NOT NULL,
    received_at DATETIME NOT NULL,
    CONSTRAINT pk_provider_callback_logs PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_provider_callback_logs_payment_id ON provider_callback_logs (payment_id);
