package com.eeasyshopping.cartservice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

public record UpdateCartItemRequest(
        @NotNull(message = "Số lượng phải là số nguyên từ 1 đến 100.")
        @Min(value = 1, message = "Số lượng phải là số nguyên từ 1 đến 100.")
        @Max(value = 100, message = "Số lượng phải là số nguyên từ 1 đến 100.")
        @JsonDeserialize(using = StrictIntegerDeserializer.class)
        Integer quantity,

        @NotNull(message = "expectedVersion là bắt buộc.")
        @Min(value = 0L, message = "expectedVersion phải là số nguyên không âm.")
        @JsonDeserialize(using = StrictLongDeserializer.class)
        Long expectedVersion
) {
}
