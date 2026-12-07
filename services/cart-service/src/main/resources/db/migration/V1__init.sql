CREATE TABLE cart (
    id CHAR(36) NOT NULL,
    owner_id CHAR(36) NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_cart_owner_id (owner_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE cart_item (
    id CHAR(36) NOT NULL,
    cart_id CHAR(36) NOT NULL,
    sku_id CHAR(36) NOT NULL,
    quantity INT NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    deleted_at DATETIME NULL,
    active_marker TINYINT GENERATED ALWAYS AS (CASE WHEN deleted_at IS NULL THEN 1 ELSE NULL END) STORED,
    PRIMARY KEY (id),
    CONSTRAINT fk_cart_item_cart FOREIGN KEY (cart_id) REFERENCES cart (id),
    CONSTRAINT chk_cart_item_qty CHECK (quantity BETWEEN 1 AND 100),
    UNIQUE KEY uq_cart_item_active (cart_id, sku_id, active_marker),
    INDEX idx_cart_item_cart_id (cart_id),
    INDEX idx_cart_item_cart_sku (cart_id, sku_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE processed_order_event (
    order_id CHAR(36) NOT NULL,
    processed_at DATETIME NOT NULL,
    outcome VARCHAR(32) NOT NULL DEFAULT 'COMPLETED',
    PRIMARY KEY (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
