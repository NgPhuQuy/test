package com.eeasyshopping.shopservice.dto;

import java.time.LocalDateTime;

public record CategoryResponse(
        String id,
        String name,
        String slug,
        String parentId,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
