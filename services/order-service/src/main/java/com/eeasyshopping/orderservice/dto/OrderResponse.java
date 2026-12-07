package com.eeasyshopping.orderservice.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(
        String id,
        String userId,
        String status,
        BigDecimal totalAmount,
        BigDecimal shippingFee,
        BigDecimal discountAmount,
        String shippingRecipientName,
        String shippingRecipientPhone,
        String shippingAddressText,
        String reservationKey,
        String paymentId,
        String paymentUrl,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<ShopOrderResponse> shopOrders
) {
}
