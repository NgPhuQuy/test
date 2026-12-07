package com.eeasyshopping.orderservice.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record ShopOrderResponse(
        String id,
        String orderId,
        String shopId,
        String shopName,
        String status,
        BigDecimal subtotalAmount,
        String shippingRecipientName,
        String shippingRecipientPhone,
        String shippingAddressText,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<OrderItemResponse> items
) {
}
