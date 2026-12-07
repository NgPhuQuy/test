package com.eeasyshopping.cartservice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import tools.jackson.databind.annotation.JsonDeserialize;

public record AddCartItemRequest(
        @NotNull(message = "skuId là bắt buộc.")
        UUID skuId,

        @NotNull(message = "Số lượng phải là số nguyên từ 1 đến 100.")
        @Min(value = 1, message = "Số lượng phải là số nguyên từ 1 đến 100.")
        @Max(value = 100, message = "Số lượng phải là số nguyên từ 1 đến 100.")
        @JsonDeserialize(using = StrictIntegerDeserializer.class)
        Integer quantity
) {
}
