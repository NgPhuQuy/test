package com.eeasyshopping.paymentservice.dto;

import com.eeasyshopping.paymentservice.domain.Payment;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentResponse(
        String id,
        String orderId,
        String userId,
        BigDecimal amount,
        String currency,
        String providerCode,
        String status,
        String idempotencyKey,
        String providerRef,
        String txnRef,
        String paymentUrl,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getOrderId(),
                payment.getUserId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getProviderCode(),
                payment.getStatus().name(),
                payment.getIdempotencyKey(),
                payment.getProviderRef(),
                payment.getTxnRef(),
                payment.getPaymentUrl(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }
}
