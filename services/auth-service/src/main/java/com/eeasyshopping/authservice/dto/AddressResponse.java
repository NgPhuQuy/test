package com.eeasyshopping.authservice.dto;

import java.time.LocalDateTime;

public record AddressResponse(
        String id,
        String userId,
        String recipientName,
        String phone,
        String street,
        String ward,
        String district,
        String city,
        boolean isDefault,
        String fullAddress,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
