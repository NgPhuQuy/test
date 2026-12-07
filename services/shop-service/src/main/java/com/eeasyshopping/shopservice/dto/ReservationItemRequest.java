package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record ReservationItemRequest(
        @NotBlank(message = "skuId không được để trống")
        String skuId,

        @Min(value = 1, message = "quantity phải lớn hơn hoặc bằng 1")
        int quantity
) {
}
