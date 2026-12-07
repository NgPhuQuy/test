package com.eeasyshopping.cartservice.dto;

public record OrderPlacedResponse(
        String orderId,
        String outcome,
        boolean duplicate
) {
}
