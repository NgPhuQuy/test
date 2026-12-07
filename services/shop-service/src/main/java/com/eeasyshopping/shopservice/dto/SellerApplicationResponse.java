package com.eeasyshopping.shopservice.dto;

import java.time.LocalDateTime;

public record SellerApplicationResponse(
        String id,
        String userId,
        String shopName,
        String businessLicense,
        String idCardNumber,
        String taxCode,
        String contactPhone,
        String address,
        String status,
        String rejectionReason,
        String reviewedBy,
        LocalDateTime reviewedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
