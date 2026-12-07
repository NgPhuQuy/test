package com.eeasyshopping.cartservice.client;

import java.math.BigDecimal;
import java.util.List;

public record ShopBatchGetResponse(List<ShopSkuItem> items) {

    public record ShopSkuItem(
            String skuId,
            Boolean sellable,
            BigDecimal currentPrice,
            Boolean exists,
            String status
    ) {
    }
}
