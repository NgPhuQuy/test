package com.eeasyshopping.paymentservice.dto;

public record VnPayReturnResponse(
        String paymentId,
        String orderId,
        String status,
        String providerRef,
        String responseCode
) {
}
