package com.eeasyshopping.cartservice.security;

import java.util.List;

public record AuthenticatedUser(
        String userId,
        String email,
        boolean emailVerified,
        List<String> roles,
        List<String> permissions
) {
}
