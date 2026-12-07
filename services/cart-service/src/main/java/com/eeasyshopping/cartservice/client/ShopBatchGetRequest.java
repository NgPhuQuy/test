package com.eeasyshopping.cartservice.client;

import java.util.List;

public record ShopBatchGetRequest(List<String> skuIds) {
}
