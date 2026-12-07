package com.eeasyshopping.shopservice.security;

import com.eeasyshopping.shopservice.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static AuthenticatedUser requireUser(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Chưa xác thực hoặc token không hợp lệ.");
        }
        return user;
    }

    public static AuthenticatedUser requireVerifiedUser(Authentication authentication) {
        AuthenticatedUser user = requireUser(authentication);
        if (!user.emailVerified()) {
            throw ApiException.forbidden("Email chưa được xác minh để thực hiện thao tác này.");
        }
        return user;
    }
}
