package com.eeasyshopping.authservice.dto;

import com.eeasyshopping.authservice.domain.UserStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateUserStatusRequest(
        @NotNull(message = "Trạng thái người dùng không được để trống")
        UserStatus status
) {
}
