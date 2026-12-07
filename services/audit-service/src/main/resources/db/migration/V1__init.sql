CREATE TABLE IF NOT EXISTS audit_logs (
    id CHAR(36) NOT NULL PRIMARY KEY,
    event_type VARCHAR(100) NOT NULL,
    actor_id CHAR(36) NULL,
    actor_role VARCHAR(64) NULL,
    action VARCHAR(100) NOT NULL,
    target_type VARCHAR(64) NOT NULL,
    target_id VARCHAR(128) NULL,
    result VARCHAR(32) NOT NULL,
    correlation_id VARCHAR(128) NULL,
    source_service VARCHAR(64) NOT NULL,
    metadata_json TEXT NULL,
    occurred_at DATETIME NOT NULL,
    INDEX idx_audit_event_type (event_type),
    INDEX idx_audit_actor_id (actor_id),
    INDEX idx_audit_correlation_id (correlation_id),
    INDEX idx_audit_occurred_at (occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
