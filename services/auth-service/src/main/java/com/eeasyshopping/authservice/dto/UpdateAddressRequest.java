package com.eeasyshopping.authservice.dto;

import jakarta.validation.constraints.Size;

public record UpdateAddressRequest(
        @Size(max = 150, message = "Tên người nhận tối đa 150 ký tự")
        String recipientName,

        @Size(max = 30, message = "Số điện thoại tối đa 30 ký tự")
        String phone,

        @Size(max = 255, message = "Địa chỉ đường tối đa 255 ký tự")
        String street,

        @Size(max = 120, message = "Phường/Xã tối đa 120 ký tự")
        String ward,

        @Size(max = 120, message = "Quận/Huyện tối đa 120 ký tự")
        String district,

        @Size(max = 120, message = "Tỉnh/Thành phố tối đa 120 ký tự")
        String city,

        Boolean isDefault
) {
}
