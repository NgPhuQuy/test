package com.eeasyshopping.notificationservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeviceTokenRequest(
        @NotBlank(message = "token không được để trống")
        @Size(max = 512, message = "token tối đa 512 ký tự")
        String token,

        @NotBlank(message = "platform không được để trống")
        @Size(max = 32, message = "platform tối đa 32 ký tự")
        String platform
) {
}
