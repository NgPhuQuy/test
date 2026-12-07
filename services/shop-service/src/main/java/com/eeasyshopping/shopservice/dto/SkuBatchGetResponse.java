package com.eeasyshopping.shopservice.dto;

import java.util.List;

public record SkuBatchGetResponse(
        List<SkuBatchItemResponse> items
) {
}
