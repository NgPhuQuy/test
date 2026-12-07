package com.eeasyshopping.authservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddressRequest(
        @NotBlank(message = "Tên người nhận không được để trống")
        @Size(max = 150, message = "Tên người nhận tối đa 150 ký tự")
        String recipientName,

        @NotBlank(message = "Số điện thoại không được để trống")
        @Size(max = 30, message = "Số điện thoại tối đa 30 ký tự")
        String phone,

        @NotBlank(message = "Địa chỉ đường không được để trống")
        @Size(max = 255, message = "Địa chỉ đường tối đa 255 ký tự")
        String street,

        @Size(max = 120, message = "Phường/Xã tối đa 120 ký tự")
        String ward,

        @NotBlank(message = "Quận/Huyện không được để trống")
        @Size(max = 120, message = "Quận/Huyện tối đa 120 ký tự")
        String district,

        @NotBlank(message = "Tỉnh/Thành phố không được để trống")
        @Size(max = 120, message = "Tỉnh/Thành phố tối đa 120 ký tự")
        String city,

        Boolean isDefault
) {
}
