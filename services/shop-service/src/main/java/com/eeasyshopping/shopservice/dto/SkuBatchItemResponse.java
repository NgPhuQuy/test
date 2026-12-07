package com.eeasyshopping.shopservice.dto;

import java.math.BigDecimal;

public record SkuBatchItemResponse(
        String skuId,
        boolean exists,
        boolean sellable,
        BigDecimal currentPrice,
        int availableStock,
        String skuCode,
        String productName,
        String variantDescription,
        String shopId,
        String shopName
) {
}
