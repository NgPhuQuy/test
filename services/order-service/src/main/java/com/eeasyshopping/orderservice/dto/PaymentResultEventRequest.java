package com.eeasyshopping.orderservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record PaymentResultEventRequest(
        @NotBlank(message = "orderId không được để trống")
        @Size(max = 36, message = "orderId tối đa 36 ký tự")
        String orderId,

        @Size(max = 36, message = "paymentId tối đa 36 ký tự")
        String paymentId,

        @Size(max = 32, message = "status tối đa 32 ký tự")
        String status,

        @Size(max = 128, message = "providerRef tối đa 128 ký tự")
        String providerRef,

        @Size(max = 64, message = "eventType tối đa 64 ký tự")
        String eventType,

        @DecimalMin(value = "0", inclusive = false, message = "Số tiền thanh toán phải lớn hơn 0")
        BigDecimal amount
) {
}
