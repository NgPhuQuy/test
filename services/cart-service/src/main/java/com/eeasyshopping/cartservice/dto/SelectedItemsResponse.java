package com.eeasyshopping.cartservice.dto;

import java.util.List;

public record SelectedItemsResponse(
        String userId,
        List<SelectedCartItemResponse> items
) {
}
