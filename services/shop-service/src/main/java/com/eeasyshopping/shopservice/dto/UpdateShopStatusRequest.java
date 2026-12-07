package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateShopStatusRequest(
        @NotBlank(message = "status không được để trống")
        @Size(max = 32, message = "status tối đa 32 ký tự")
        String status
) {
}
