package com.eeasyshopping.cartservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.annotation.JsonDeserialize;

public record OrderPlacedEventRequest(
        @NotNull(message = "orderId là bắt buộc.")
        UUID orderId,

        @NotNull(message = "userId là bắt buộc.")
        UUID userId,

        @NotNull(message = "purchasedItems là bắt buộc.")
        List<@Valid PurchasedItemPayload> purchasedItems
) {

    public record PurchasedItemPayload(
            @NotNull(message = "cartItemId là bắt buộc.")
            UUID cartItemId,

            @NotNull(message = "skuId là bắt buộc.")
            UUID skuId,

            @NotNull(message = "quantity là bắt buộc.")
            @Min(value = 1, message = "quantity phải từ 1 đến 100.")
            @Max(value = 100, message = "quantity phải từ 1 đến 100.")
            @JsonDeserialize(using = StrictIntegerDeserializer.class)
            Integer quantity,

            @NotNull(message = "version là bắt buộc.")
            @Min(value = 0L, message = "version phải là số nguyên không âm.")
            @JsonDeserialize(using = StrictLongDeserializer.class)
            Long version
    ) {
    }
}
