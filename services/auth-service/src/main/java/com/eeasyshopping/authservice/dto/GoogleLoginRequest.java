package com.eeasyshopping.authservice.dto;

public record GoogleLoginRequest(
        String code,
        String idToken,
        String email,
        String fullName,
        String googleSub
) {
}
