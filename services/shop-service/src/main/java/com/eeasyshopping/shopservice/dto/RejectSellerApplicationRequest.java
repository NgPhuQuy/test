package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectSellerApplicationRequest(
        @NotBlank(message = "reason không được để trống")
        @Size(max = 500, message = "reason tối đa 500 ký tự")
        String reason
) {
}
