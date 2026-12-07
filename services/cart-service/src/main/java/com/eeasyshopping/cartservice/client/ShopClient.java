package com.eeasyshopping.cartservice.client;

import java.util.Collection;
import java.util.Map;

public interface ShopClient {

    Map<String, ShopSkuInfo> batchGetSkus(Collection<String> skuIds);
}
