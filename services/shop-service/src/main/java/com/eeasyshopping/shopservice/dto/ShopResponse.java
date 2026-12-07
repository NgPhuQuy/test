package com.eeasyshopping.shopservice.dto;

import java.time.LocalDateTime;

public record ShopResponse(
        String id,
        String ownerId,
        String name,
        String description,
        String address,
        String phone,
        String logoUrl,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
