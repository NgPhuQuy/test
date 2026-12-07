package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateInventoryRequest(
        @NotNull(message = "stockQuantity không được để trống")
        @Min(value = 0, message = "stockQuantity phải lớn hơn hoặc bằng 0")
        Integer stockQuantity
) {
}
