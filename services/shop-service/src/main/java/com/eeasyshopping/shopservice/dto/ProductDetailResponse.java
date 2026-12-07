package com.eeasyshopping.shopservice.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ProductDetailResponse(
        String id,
        String shopId,
        String shopName,
        String name,
        String description,
        String status,
        List<String> categoryIds,
        List<ProductImageResponse> images,
        List<SkuResponse> skus,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
