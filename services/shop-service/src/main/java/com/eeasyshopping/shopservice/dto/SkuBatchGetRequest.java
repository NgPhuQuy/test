package com.eeasyshopping.shopservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record SkuBatchGetRequest(
        @NotEmpty(message = "skuIds không được để trống")
        List<@NotBlank(message = "skuId không được để trống") String> skuIds
) {
}
