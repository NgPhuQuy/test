package com.eeasyshopping.authservice.dto;

public record InternalAddressResponse(
        String id,
        String userId,
        String recipientName,
        String phone,
        String street,
        String ward,
        String district,
        String city,
        String fullAddress
) {
}
