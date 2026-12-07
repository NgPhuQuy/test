package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record AddCollectionProductRequest(
        @NotBlank(message = "productId không được để trống")
        String productId,

        @Min(value = 0, message = "sortOrder phải lớn hơn hoặc bằng 0")
        Integer sortOrder
) {
}
