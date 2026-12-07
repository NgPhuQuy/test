package com.eeasyshopping.orderservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CheckoutRequest(
        @NotEmpty(message = "Danh sách sản phẩm thanh toán không được để trống")
        List<@NotBlank(message = "cartItemId không được để trống") String> cartItemIds,

        @NotBlank(message = "addressId không được để trống")
        @Size(max = 36, message = "addressId tối đa 36 ký tự")
        String addressId,

        @Size(max = 32, message = "paymentMethod tối đa 32 ký tự")
        String paymentMethod,

        @Size(max = 128, message = "idempotencyKey tối đa 128 ký tự")
        String idempotencyKey
) {
}
