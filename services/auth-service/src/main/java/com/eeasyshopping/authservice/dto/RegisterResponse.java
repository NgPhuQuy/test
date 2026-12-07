package com.eeasyshopping.authservice.dto;

public record RegisterResponse(
        String userId,
        String email,
        String fullName,
        boolean emailVerified,
        String verificationToken
) {
}
