package com.eeasyshopping.shopservice.dto;

public record ReservationActionResponse(
        String idempotencyKey,
        String status
) {
}
