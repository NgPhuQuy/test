package com.eeasyshopping.cartservice.dto;

public record SelectedCartItemResponse(
        String cartItemId,
        String skuId,
        int quantity,
        long version
) {
}
