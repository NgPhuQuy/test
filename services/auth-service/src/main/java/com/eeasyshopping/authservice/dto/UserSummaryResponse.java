package com.eeasyshopping.authservice.dto;

import com.eeasyshopping.authservice.domain.UserStatus;
import java.util.List;

public record UserSummaryResponse(
        String id,
        String email,
        String fullName,
        String phone,
        boolean emailVerified,
        UserStatus status,
        List<String> roles,
        List<String> permissions
) {
}
