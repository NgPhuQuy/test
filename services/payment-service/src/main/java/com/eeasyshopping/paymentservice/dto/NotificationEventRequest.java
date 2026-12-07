package com.eeasyshopping.paymentservice.dto;

import java.math.BigDecimal;

public record NotificationEventRequest(
        String eventType,
        String userId,
        String orderId,
        String paymentId,
        String status,
        BigDecimal amount,
        String providerRef,
        String title,
        String content
) {
}
