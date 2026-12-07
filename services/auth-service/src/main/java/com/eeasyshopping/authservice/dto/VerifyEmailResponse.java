package com.eeasyshopping.authservice.dto;

public record VerifyEmailResponse(
        boolean verified,
        String userId,
        String email
) {
}
