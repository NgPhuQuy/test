package com.eeasyshopping.paymentservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreatePaymentRequest(
        @NotBlank(message = "orderId không được để trống")
        @Size(max = 36, message = "orderId tối đa 36 ký tự")
        String orderId,

        @Size(max = 36, message = "userId tối đa 36 ký tự")
        String userId,

        @NotNull(message = "amount không được để trống")
        @DecimalMin(value = "0", inclusive = false, message = "Số tiền thanh toán phải lớn hơn 0")
        BigDecimal amount,

        @NotBlank(message = "idempotencyKey không được để trống")
        @Size(max = 128, message = "idempotencyKey tối đa 128 ký tự")
        String idempotencyKey,

        @Size(max = 32, message = "providerCode tối đa 32 ký tự")
        String providerCode
) {
}
