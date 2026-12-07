package com.eeasyshopping.apigateway.security;

import java.util.List;

/**
 * Verified JWT principal claims extracted by {@link JwtVerifier}.
 */
public record AuthenticatedUser(
        String userId,
        String email,
        boolean emailVerified,
        List<String> roles,
        List<String> permissions
) {
}
