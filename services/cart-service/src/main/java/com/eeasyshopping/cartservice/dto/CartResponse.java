package com.eeasyshopping.cartservice.dto;

import java.util.List;

public record CartResponse(
        String cartId,
        List<CartItemResponse> items
) {
}
