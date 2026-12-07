package com.eeasyshopping.shopservice.dto;

import java.time.LocalDateTime;

public record InventoryResponse(
        String skuId,
        int stockQuantity,
        int reservedQuantity,
        int availableStock,
        LocalDateTime updatedAt
) {
}
