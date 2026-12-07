package com.eeasyshopping.paymentservice.dto;

public record PaymentCreateResult(
        PaymentResponse payment,
        boolean created
) {
}
