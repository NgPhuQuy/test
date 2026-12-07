package com.eeasyshopping.authservice.dto;

public record LogoutRequest(
        String refreshToken
) {
}
