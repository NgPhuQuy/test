package com.eeasyshopping.orderservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.eeasyshopping.orderservice.client.DownstreamClient;
import com.eeasyshopping.orderservice.client.DownstreamDtos.AddressSnapshot;
import com.eeasyshopping.orderservice.client.DownstreamDtos.CartSelectedItem;
import com.eeasyshopping.orderservice.client.DownstreamDtos.InventoryReservationResponse;
import com.eeasyshopping.orderservice.client.DownstreamDtos.ReservationItemRequest;
import com.eeasyshopping.orderservice.client.DownstreamDtos.ShopMeResponse;
import com.eeasyshopping.orderservice.common.ApiException;
import com.eeasyshopping.orderservice.security.CorrelationIdFilter;
import com.eeasyshopping.orderservice.security.JwtAndServiceAuthFilter;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class DownstreamClientTest {

    private MockRestServiceServer server;
    private DownstreamClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new DownstreamClient(
                builder,
                "http://auth:8081",
                "http://shop:8082",
                "http://cart:8083",
                "http://payment:8085",
                "http://notification:8086",
                "http://audit:8087",
                "svc-secret",
                "X-Correlation-Id",
                15
        );
        MDC.put(CorrelationIdFilter.MDC_KEY, "corr-test-123");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void forwardsServiceTokenAndCorrelationIdOnCartAuthAndShopCalls() {
        server.expect(requestTo("http://cart:8083/api/cart/users/u1/selected-items?ids=c1,c2"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "svc-secret"))
                .andExpect(header("X-Correlation-Id", "corr-test-123"))
                .andRespond(withSuccess(
                        """
                        [{"cartItemId":"c1","skuId":"s1","quantity":2,"version":4}]
                        """,
                        MediaType.APPLICATION_JSON
                ));
        server.expect(requestTo("http://auth:8081/api/users/u1/addresses/addr-1"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "svc-secret"))
                .andExpect(header("X-Correlation-Id", "corr-test-123"))
                .andRespond(withSuccess(
                        """
                        {"id":"addr-1","recipientName":"Tester","recipientPhone":"0900","fullAddress":"Hanoi"}
                        """,
                        MediaType.APPLICATION_JSON
                ));
        server.expect(requestTo("http://shop:8082/api/inventory/reservations"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "svc-secret"))
                .andExpect(header("X-Correlation-Id", "corr-test-123"))
                .andRespond(withSuccess(
                        """
                        {
                          "reservationKey":"res-1",
                          "items":[{
                            "skuId":"s1","skuCode":"SKU1","productName":"Item 1",
                            "unitPrice":50000.00,"quantity":2,"shopId":"sh1","shopName":"Shop 1"
                          }]
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        List<CartSelectedItem> items = client.getSelectedCartItems("u1", List.of("c1", "c2"));
        assertThat(items).hasSize(1);
        assertThat(items.get(0).skuId()).isEqualTo("s1");

        AddressSnapshot addr = client.getUserAddress("u1", "addr-1");
        assertThat(addr.recipientName()).isEqualTo("Tester");

        InventoryReservationResponse res = client.reserveInventory(
                "res-1", List.of(new ReservationItemRequest("s1", 2))
        );
        assertThat(res.reservationKey()).isEqualTo("res-1");
        assertThat(res.items().get(0).unitPrice()).isEqualByComparingTo(new BigDecimal("50000.00"));

        server.verify();
    }

    @Test
    void forwardsBearerJwtOnGetMyShopAndMapsConflict() {
        server.expect(requestTo("http://shop:8082/api/shops/me"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer seller-jwt-token"))
                .andExpect(header("X-Correlation-Id", "corr-test-123"))
                .andRespond(withSuccess(
                        """
                        {"id":"shop-99","name":"My Shop"}
                        """,
                        MediaType.APPLICATION_JSON
                ));
        server.expect(requestTo("http://shop:8082/api/inventory/reservations"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        ShopMeResponse shop = client.getMyShop("Bearer seller-jwt-token");
        assertThat(shop.id()).isEqualTo("shop-99");
        assertThat(shop.name()).isEqualTo("My Shop");

        assertThatThrownBy(() -> client.reserveInventory("res-2", List.of(new ReservationItemRequest("s1", 99))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        server.verify();
    }

    @Test
    void restockInventoryPostsToRestockEndpointWithServiceHeaders() {
        server.expect(requestTo("http://shop:8082/api/inventory/reservations/res-paid-1/restock"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "svc-secret"))
                .andExpect(header("X-Correlation-Id", "corr-test-123"))
                .andRespond(withSuccess());

        client.restockInventory("res-paid-1");

        server.verify();
    }
}
