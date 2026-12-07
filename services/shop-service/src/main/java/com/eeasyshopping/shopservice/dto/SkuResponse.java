package com.eeasyshopping.shopservice.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SkuResponse(
        String id,
        String productId,
        String skuCode,
        String variantDescription,
        BigDecimal price,
        String status,
        int stockQuantity,
        int reservedQuantity,
        int availableStock,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
