package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateSkuRequest(
        @NotBlank(message = "skuCode không được để trống")
        @Size(max = 100, message = "skuCode tối đa 100 ký tự")
        String skuCode,

        @Size(max = 255, message = "variantDescription tối đa 255 ký tự")
        String variantDescription,

        @NotNull(message = "price không được để trống")
        @DecimalMin(value = "0.00", message = "price phải lớn hơn hoặc bằng 0")
        BigDecimal price,

        @Min(value = 0, message = "initialStock phải lớn hơn hoặc bằng 0")
        Integer initialStock,

        @Size(max = 32, message = "status tối đa 32 ký tự")
        String status
) {
}
