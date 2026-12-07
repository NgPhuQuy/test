package com.eeasyshopping.shopservice.dto;

public record MediaUploadResponse(
        String id,
        String url,
        String contentType,
        long sizeBytes
) {
}
