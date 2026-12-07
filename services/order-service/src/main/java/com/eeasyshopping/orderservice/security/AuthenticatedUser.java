package com.eeasyshopping.orderservice.security;

import java.util.List;

public record AuthenticatedUser(
        String userId,
        String email,
        boolean emailVerified,
        List<String> roles,
        List<String> permissions
) {
}
