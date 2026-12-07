package com.eeasyshopping.shopservice.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ReservationResponse(
        String idempotencyKey,
        String status,
        LocalDateTime expiresAt,
        List<ReservationItemResponse> items
) {
}
