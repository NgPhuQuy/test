package com.eeasyshopping.authservice.dto;

public record AssignPermissionRequest(
        String permissionId,
        String permissionCode
) {
}
