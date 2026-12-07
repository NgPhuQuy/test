package com.eeasyshopping.shopservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateReservationRequest(
        @NotBlank(message = "idempotencyKey không được để trống")
        @Size(max = 128, message = "idempotencyKey tối đa 128 ký tự")
        String idempotencyKey,

        @Size(max = 36, message = "orderId tối đa 36 ký tự")
        String orderId,

        @NotEmpty(message = "items không được để trống")
        List<@Valid ReservationItemRequest> items
) {
}
