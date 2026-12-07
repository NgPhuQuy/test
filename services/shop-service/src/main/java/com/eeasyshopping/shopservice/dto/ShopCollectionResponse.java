package com.eeasyshopping.shopservice.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ShopCollectionResponse(
        String id,
        String shopId,
        String name,
        String description,
        String status,
        List<CollectionItemResponse> items,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
