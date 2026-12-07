package com.eeasyshopping.shopservice.dto;

import java.math.BigDecimal;

public record ReservationItemResponse(
        String skuId,
        String skuCode,
        String productName,
        String variantDescription,
        BigDecimal unitPrice,
        int quantity,
        String shopId,
        String shopName
) {
}
