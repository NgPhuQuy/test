package com.eeasyshopping.shopservice.dto;

public record CollectionItemResponse(
        String productId,
        String productName,
        int sortOrder
) {
}
