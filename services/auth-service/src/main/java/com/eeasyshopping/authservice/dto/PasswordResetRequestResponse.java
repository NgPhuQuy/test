package com.eeasyshopping.authservice.dto;

public record PasswordResetRequestResponse(
        String message,
        String resetToken
) {
}
