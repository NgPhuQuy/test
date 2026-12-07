package com.eeasyshopping.cartservice.client;

import com.eeasyshopping.cartservice.domain.SkuVerificationStatus;
import com.eeasyshopping.cartservice.security.CorrelationIdFilter;
import com.eeasyshopping.cartservice.security.JwtAndServiceAuthFilter;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class RestShopClient implements ShopClient {

    private static final Logger LOG = LoggerFactory.getLogger(RestShopClient.class);

    private final RestClient restClient;
    private final String serviceAuthToken;
    private final String correlationHeader;

    public RestShopClient(
            @Value("${app.services.shop-url:http://localhost:8082}") String shopUrl,
            @Value("${app.services.shop-timeout-ms:3000}") long timeoutMs,
            @Value("${app.service-auth.token:}") String serviceAuthToken,
            @Value("${app.correlation.header:X-Correlation-Id}") String correlationHeader
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.restClient = RestClient.builder()
                .baseUrl(shopUrl)
                .requestFactory(requestFactory)
                .build();
        this.serviceAuthToken = serviceAuthToken;
        this.correlationHeader = correlationHeader;
    }

    @Override
    public Map<String, ShopSkuInfo> batchGetSkus(Collection<String> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return Map.of();
        }
        Set<String> distinctIds = new LinkedHashSet<>(skuIds);
        List<String> requestIds = new ArrayList<>(distinctIds);
        Map<String, ShopSkuInfo> result = new LinkedHashMap<>();

        try {
            RestClient.RequestBodySpec requestSpec = restClient.post()
                    .uri("/api/skus/batch-get")
                    .contentType(MediaType.APPLICATION_JSON);
            if (serviceAuthToken != null && !serviceAuthToken.isBlank()) {
                requestSpec = requestSpec.header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, serviceAuthToken);
            }
            String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (correlationId != null && !correlationId.isBlank()) {
                requestSpec = requestSpec.header(correlationHeader, correlationId);
            }
            ShopBatchGetResponse response = requestSpec
                    .body(new ShopBatchGetRequest(requestIds))
                    .retrieve()
                    .body(ShopBatchGetResponse.class);

            if (response != null && response.items() != null) {
                for (ShopBatchGetResponse.ShopSkuItem item : response.items()) {
                    if (item == null || item.skuId() == null) {
                        continue;
                    }
                    result.put(item.skuId(), mapItem(item));
                }
            }
        } catch (Exception ex) {
            LOG.warn("Shop batch-get call failed for {} SKUs: {}", requestIds.size(), ex.getMessage());
            result.clear();
        }

        for (String skuId : distinctIds) {
            result.putIfAbsent(skuId, new ShopSkuInfo(skuId, SkuVerificationStatus.UNVERIFIED, null));
        }
        return result;
    }

    private ShopSkuInfo mapItem(ShopBatchGetResponse.ShopSkuItem item) {
        if (Boolean.FALSE.equals(item.exists()) || "MISSING".equalsIgnoreCase(item.status())) {
            return new ShopSkuInfo(item.skuId(), SkuVerificationStatus.CONFIRMED_MISSING, null);
        }
        BigDecimal price = item.currentPrice();
        if (Boolean.TRUE.equals(item.sellable())) {
            return new ShopSkuInfo(item.skuId(), SkuVerificationStatus.CONFIRMED_SELLABLE, price);
        }
        if (Boolean.FALSE.equals(item.sellable())) {
            return new ShopSkuInfo(item.skuId(), SkuVerificationStatus.CONFIRMED_UNSELLABLE, price);
        }
        return new ShopSkuInfo(item.skuId(), SkuVerificationStatus.UNVERIFIED, null);
    }
}
