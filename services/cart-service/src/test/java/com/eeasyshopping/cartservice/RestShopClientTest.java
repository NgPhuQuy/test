package com.eeasyshopping.cartservice;

import static org.assertj.core.api.Assertions.assertThat;

import com.eeasyshopping.cartservice.client.RestShopClient;
import com.eeasyshopping.cartservice.client.ShopSkuInfo;
import com.eeasyshopping.cartservice.domain.SkuVerificationStatus;
import com.eeasyshopping.cartservice.security.CorrelationIdFilter;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class RestShopClientTest {

    @Test
    void batchGetSkusForwardsHeadersAndMapsMissingItemToUnverified() throws IOException {
        AtomicReference<String> receivedServiceToken = new AtomicReference<>();
        AtomicReference<String> receivedCorrelationId = new AtomicReference<>();

        String skuSellable = "11111111-1111-1111-1111-111111111111";
        String skuUnsellable = "22222222-2222-2222-2222-222222222222";
        String skuMissingConfirmed = "33333333-3333-3333-3333-333333333333";
        String skuOmittedFromResponse = "44444444-4444-4444-4444-444444444444";

        String responseBody = """
                {
                  "items": [
                    {
                      "skuId": "%s",
                      "sellable": true,
                      "currentPrice": 150000.00
                    },
                    {
                      "skuId": "%s",
                      "sellable": false,
                      "currentPrice": 99000.00
                    },
                    {
                      "skuId": "%s",
                      "sellable": false,
                      "exists": false
                    }
                  ]
                }
                """.formatted(skuSellable, skuUnsellable, skuMissingConfirmed);

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/skus/batch-get", exchange -> {
            receivedServiceToken.set(exchange.getRequestHeaders().getFirst("X-Service-Token"));
            receivedCorrelationId.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            MDC.put(CorrelationIdFilter.MDC_KEY, "corr-shop-test-1");
            String baseUrl = "http://localhost:" + server.getAddress().getPort();
            RestShopClient client = new RestShopClient(baseUrl, 3000L, "svc-secret", "X-Correlation-Id");

            Map<String, ShopSkuInfo> result = client.batchGetSkus(List.of(
                    skuSellable, skuUnsellable, skuMissingConfirmed, skuOmittedFromResponse
            ));

            assertThat(receivedServiceToken.get()).isEqualTo("svc-secret");
            assertThat(receivedCorrelationId.get()).isEqualTo("corr-shop-test-1");

            assertThat(result.get(skuSellable).status()).isEqualTo(SkuVerificationStatus.CONFIRMED_SELLABLE);
            assertThat(result.get(skuSellable).currentPrice()).isEqualByComparingTo(new BigDecimal("150000.00"));

            assertThat(result.get(skuUnsellable).status()).isEqualTo(SkuVerificationStatus.CONFIRMED_UNSELLABLE);
            assertThat(result.get(skuUnsellable).currentPrice()).isEqualByComparingTo(new BigDecimal("99000.00"));

            assertThat(result.get(skuMissingConfirmed).status()).isEqualTo(SkuVerificationStatus.CONFIRMED_MISSING);
            assertThat(result.get(skuMissingConfirmed).currentPrice()).isNull();

            // Scenario 14: SKU omitted from Shop response MUST be UNVERIFIED, never UNAVAILABLE
            assertThat(result.get(skuOmittedFromResponse).status()).isEqualTo(SkuVerificationStatus.UNVERIFIED);
            assertThat(result.get(skuOmittedFromResponse).currentPrice()).isNull();
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
            server.stop(0);
        }
    }

    @Test
    void batchGetSkusReturnsUnverifiedOnServerErrorOrTimeout() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/skus/batch-get", exchange -> {
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        server.start();

        try {
            String skuId = "11111111-1111-1111-1111-111111111111";
            String baseUrl = "http://localhost:" + server.getAddress().getPort();
            RestShopClient client = new RestShopClient(baseUrl, 500L, "svc-secret", "X-Correlation-Id");

            Map<String, ShopSkuInfo> result = client.batchGetSkus(List.of(skuId));
            assertThat(result.get(skuId).status()).isEqualTo(SkuVerificationStatus.UNVERIFIED);
            assertThat(result.get(skuId).currentPrice()).isNull();
        } finally {
            server.stop(0);
        }
    }
}
