package com.eeasyshopping.authservice.dto;

import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(max = 150, message = "Họ tên tối đa 150 ký tự")
        String fullName,

        @Size(max = 30, message = "Số điện thoại tối đa 30 ký tự")
        String phone
) {
}
