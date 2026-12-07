package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record UpdateSkuRequest(
        @Size(max = 100, message = "skuCode tối đa 100 ký tự")
        String skuCode,

        @Size(max = 255, message = "variantDescription tối đa 255 ký tự")
        String variantDescription,

        @DecimalMin(value = "0.00", message = "price phải lớn hơn hoặc bằng 0")
        BigDecimal price,

        @Size(max = 32, message = "status tối đa 32 ký tự")
        String status
) {
}
