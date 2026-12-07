package com.eeasyshopping.orderservice.domain;

public enum OrderStatus {
    PENDING_PAYMENT,
    PAID,
    PROCESSING,
    COMPLETED,
    CANCELLED,
    PAYMENT_FAILED
}
