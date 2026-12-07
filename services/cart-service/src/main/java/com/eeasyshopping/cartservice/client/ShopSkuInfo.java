package com.eeasyshopping.cartservice.client;

import com.eeasyshopping.cartservice.domain.SkuVerificationStatus;
import java.math.BigDecimal;

public record ShopSkuInfo(
        String skuId,
        SkuVerificationStatus status,
        BigDecimal currentPrice
) {
}
