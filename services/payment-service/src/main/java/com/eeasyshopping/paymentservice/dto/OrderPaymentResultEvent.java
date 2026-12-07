package com.eeasyshopping.paymentservice.dto;

import java.math.BigDecimal;

public record OrderPaymentResultEvent(
        String orderId,
        String paymentId,
        String status,
        BigDecimal amount,
        String providerRef,
        String eventType
) {
}
