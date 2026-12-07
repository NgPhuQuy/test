package com.eeasyshopping.shopservice.dto;

public record ProductImageResponse(
        String id,
        String url,
        int sortOrder
) {
}
