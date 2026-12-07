package com.eeasyshopping.orderservice.domain;

public enum ShopOrderStatus {
    PENDING_PAYMENT,
    CONFIRMED,
    PACKING,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    public boolean canTransitionTo(ShopOrderStatus target) {
        return switch (this) {
            case CONFIRMED -> target == PACKING || target == CANCELLED;
            case PACKING -> target == SHIPPED;
            case SHIPPED -> target == DELIVERED;
            default -> false;
        };
    }
}
