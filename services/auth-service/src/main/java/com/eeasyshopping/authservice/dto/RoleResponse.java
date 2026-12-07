package com.eeasyshopping.authservice.dto;

import java.util.List;

public record RoleResponse(
        String id,
        String name,
        String description,
        List<PermissionResponse> permissions
) {
}
