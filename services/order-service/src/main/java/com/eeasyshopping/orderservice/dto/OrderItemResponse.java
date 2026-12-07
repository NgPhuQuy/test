package com.eeasyshopping.orderservice.dto;

import java.math.BigDecimal;

public record OrderItemResponse(
        String id,
        String skuId,
        String skuCode,
        String productName,
        String variantDescription,
        BigDecimal unitPrice,
        Integer quantity,
        BigDecimal lineTotal,
        BigDecimal discountAmount,
        String cartItemId,
        Long cartItemVersion
) {
}
