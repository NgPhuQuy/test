package com.eeasyshopping.authservice.dto;

import java.util.List;

public record UserRolesResponse(
        String userId,
        List<String> roles
) {
}
