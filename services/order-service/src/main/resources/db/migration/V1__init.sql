CREATE TABLE IF NOT EXISTS checkout_requests (
    id CHAR(36) NOT NULL PRIMARY KEY,
    user_id CHAR(36) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    order_id CHAR(36) NULL,
    status VARCHAR(32) NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    INDEX idx_checkout_user_id (user_id),
    INDEX idx_checkout_order_id (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS orders (
    id CHAR(36) NOT NULL PRIMARY KEY,
    user_id CHAR(36) NOT NULL,
    status VARCHAR(32) NOT NULL,
    total_amount DECIMAL(12,2) NOT NULL,
    shipping_fee DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    shipping_recipient_name VARCHAR(150) NOT NULL,
    shipping_recipient_phone VARCHAR(30) NOT NULL,
    shipping_address_text VARCHAR(500) NOT NULL,
    reservation_key VARCHAR(128) NOT NULL,
    payment_id CHAR(36) NULL,
    payment_url TEXT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    deleted_at DATETIME NULL,
    INDEX idx_orders_user_created (user_id, created_at),
    INDEX idx_orders_status (status),
    INDEX idx_orders_deleted_at (deleted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS shop_orders (
    id CHAR(36) NOT NULL PRIMARY KEY,
    order_id CHAR(36) NOT NULL,
    shop_id CHAR(36) NOT NULL,
    shop_name VARCHAR(200) NOT NULL,
    status VARCHAR(32) NOT NULL,
    subtotal_amount DECIMAL(12,2) NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT fk_shop_orders_order FOREIGN KEY (order_id) REFERENCES orders(id),
    INDEX idx_shop_orders_order_id (order_id),
    INDEX idx_shop_orders_shop_created (shop_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS order_items (
    id CHAR(36) NOT NULL PRIMARY KEY,
    shop_order_id CHAR(36) NOT NULL,
    sku_id CHAR(36) NOT NULL,
    sku_code VARCHAR(100) NOT NULL,
    product_name VARCHAR(255) NOT NULL,
    variant_description VARCHAR(255) NULL,
    unit_price DECIMAL(12,2) NOT NULL,
    quantity INT NOT NULL,
    line_total DECIMAL(12,2) NOT NULL,
    discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    cart_item_id CHAR(36) NULL,
    cart_item_version BIGINT NULL,
    CONSTRAINT fk_order_items_shop_order FOREIGN KEY (shop_order_id) REFERENCES shop_orders(id),
    INDEX idx_order_items_shop_order_id (shop_order_id),
    INDEX idx_order_items_sku_id (sku_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
