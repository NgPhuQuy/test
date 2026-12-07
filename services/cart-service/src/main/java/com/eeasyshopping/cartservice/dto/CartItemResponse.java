package com.eeasyshopping.cartservice.dto;

import com.eeasyshopping.cartservice.domain.AvailabilityStatus;
import java.math.BigDecimal;

public record CartItemResponse(
        String itemId,
        String skuId,
        int quantity,
        long version,
        AvailabilityStatus availabilityStatus,
        boolean priceUnavailable,
        BigDecimal estimatedUnitPrice
) {
}
