package com.eeasyshopping.orderservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eeasyshopping.orderservice.client.DownstreamClient;
import com.eeasyshopping.orderservice.client.DownstreamDtos.AddressSnapshot;
import com.eeasyshopping.orderservice.client.DownstreamDtos.CartSelectedItem;
import com.eeasyshopping.orderservice.client.DownstreamDtos.CreatePaymentResponse;
import com.eeasyshopping.orderservice.client.DownstreamDtos.InventoryReservationResponse;
import com.eeasyshopping.orderservice.client.DownstreamDtos.OrderPlacedEvent;
import com.eeasyshopping.orderservice.client.DownstreamDtos.ReservedSkuSnapshot;
import com.eeasyshopping.orderservice.client.DownstreamDtos.ShopMeResponse;
import com.eeasyshopping.orderservice.common.ApiException;
import com.eeasyshopping.orderservice.domain.CheckoutRequestEntity;
import com.eeasyshopping.orderservice.domain.CheckoutStatus;
import com.eeasyshopping.orderservice.domain.Order;
import com.eeasyshopping.orderservice.domain.OrderItem;
import com.eeasyshopping.orderservice.domain.OrderStatus;
import com.eeasyshopping.orderservice.domain.ShopOrder;
import com.eeasyshopping.orderservice.domain.ShopOrderStatus;
import com.eeasyshopping.orderservice.repository.CheckoutRequestRepository;
import com.eeasyshopping.orderservice.repository.OrderRepository;
import com.eeasyshopping.orderservice.repository.ShopOrderRepository;
import com.eeasyshopping.orderservice.security.JwtAndServiceAuthFilter;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class OrderServiceApplicationTests {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ShopOrderRepository shopOrderRepository;

    @Autowired
    private CheckoutRequestRepository checkoutRequestRepository;

    @MockitoBean
    private DownstreamClient downstreamClient;

    @BeforeEach
    void setUp() {
        reset(downstreamClient);
        checkoutRequestRepository.deleteAll();
        orderRepository.deleteAll();
    }

    @Test
    void contextLoads() {
    }

    @Test
    void checkoutSuccessGroupsByShopSnapshotsFieldsAndEmitsOrderPlaced() throws Exception {
        String userId = "11111111-1111-1111-1111-111111111111";
        String addressId = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
        String cartItem1 = "c1111111-1111-1111-1111-111111111111";
        String cartItem2 = "c2222222-2222-2222-2222-222222222222";
        String sku1 = "s1111111-1111-1111-1111-111111111111";
        String sku2 = "s2222222-2222-2222-2222-222222222222";
        String shop1 = "f1111111-1111-1111-1111-111111111111";
        String shop2 = "f2222222-2222-2222-2222-222222222222";

        when(downstreamClient.getSelectedCartItems(eq(userId), anyList())).thenReturn(List.of(
                new CartSelectedItem(cartItem1, sku1, 2, 3L),
                new CartSelectedItem(cartItem2, sku2, 1, 5L)
        ));
        when(downstreamClient.getUserAddress(userId, addressId)).thenReturn(
                new AddressSnapshot(addressId, "Nguyen Van A", "0901234567", "123 Le Loi, Q1, HCM")
        );
        when(downstreamClient.reserveInventory(anyString(), anyList())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            return new InventoryReservationResponse(key, List.of(
                    new ReservedSkuSnapshot(
                            sku1, "SKU-001", "Ao Thun Cotton", "Size M - Den",
                            new BigDecimal("150000.00"), 2, shop1, "Shop Mot"
                    ),
                    new ReservedSkuSnapshot(
                            sku2, "SKU-002", "Quan Jeans", "Size 32",
                            new BigDecimal("350000.00"), 1, shop2, "Shop Hai"
                    )
            ));
        });
        when(downstreamClient.createPayment(any())).thenReturn(
                new CreatePaymentResponse("pay-1111-2222", "https://pay.test/vnpay/123", "PENDING")
        );

        String payload = """
                {
                  "cartItemIds": ["%s", "%s"],
                  "addressId": "%s",
                  "paymentMethod": "VNPAY"
                }
                """.formatted(cartItem1, cartItem2, addressId);

        MvcResult result = mockMvc.perform(post("/api/orders/checkout")
                        .with(user(userId).authorities(new SimpleGrantedAuthority("ORDER_CREATE")))
                        .header("Idempotency-Key", "idem-checkout-001")
                        .header("X-Correlation-Id", "corr-checkout-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-Id", "corr-checkout-1"))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.totalAmount").value(650000.00))
                .andExpect(jsonPath("$.shippingRecipientName").value("Nguyen Van A"))
                .andExpect(jsonPath("$.shippingRecipientPhone").value("0901234567"))
                .andExpect(jsonPath("$.shippingAddressText").value("123 Le Loi, Q1, HCM"))
                .andExpect(jsonPath("$.paymentId").value("pay-1111-2222"))
                .andExpect(jsonPath("$.paymentUrl").value("https://pay.test/vnpay/123"))
                .andExpect(jsonPath("$.shopOrders.length()").value(2))
                .andExpect(jsonPath("$.shopOrders[0].shopName").value("Shop Mot"))
                .andExpect(jsonPath("$.shopOrders[0].subtotalAmount").value(300000.00))
                .andExpect(jsonPath("$.shopOrders[0].items[0].skuCode").value("SKU-001"))
                .andExpect(jsonPath("$.shopOrders[0].items[0].cartItemId").value(cartItem1))
                .andExpect(jsonPath("$.shopOrders[0].items[0].cartItemVersion").value(3))
                .andExpect(jsonPath("$.shopOrders[1].shopName").value("Shop Hai"))
                .andExpect(jsonPath("$.shopOrders[1].subtotalAmount").value(350000.00))
                .andReturn();

        JsonNode createdBody = objectMapper.readTree(result.getResponse().getContentAsString());
        String orderId = createdBody.get("id").asText();

        ArgumentCaptor<OrderPlacedEvent> eventCaptor = ArgumentCaptor.forClass(OrderPlacedEvent.class);
        verify(downstreamClient, times(1)).emitOrderPlacedToCart(eventCaptor.capture());
        assertThat(eventCaptor.getValue().orderId()).isEqualTo(orderId);
        assertThat(eventCaptor.getValue().userId()).isEqualTo(userId);
        assertThat(eventCaptor.getValue().purchasedItems()).hasSize(2);
        verify(downstreamClient, times(1)).emitNotification(any());
        verify(downstreamClient, times(1)).emitAudit(any());

        // Idempotent replay with same Idempotency-Key returns 200 OK without re-reserving or re-creating payment
        mockMvc.perform(post("/api/orders/checkout")
                        .with(user(userId).authorities(new SimpleGrantedAuthority("ORDER_CREATE")))
                        .header("Idempotency-Key", "idem-checkout-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId));

        verify(downstreamClient, times(1)).reserveInventory(anyString(), anyList());
        verify(downstreamClient, times(1)).createPayment(any());
    }

    @Test
    void checkoutPaymentFailureCompensatesByReleasingInventoryAndCancellingOrder() throws Exception {
        String userId = "11111111-1111-1111-1111-111111111111";
        String addressId = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
        String cartItem1 = "c1111111-1111-1111-1111-111111111111";
        String sku1 = "s1111111-1111-1111-1111-111111111111";
        String shop1 = "f1111111-1111-1111-1111-111111111111";

        when(downstreamClient.getSelectedCartItems(eq(userId), anyList())).thenReturn(List.of(
                new CartSelectedItem(cartItem1, sku1, 2, 1L)
        ));
        when(downstreamClient.getUserAddress(userId, addressId)).thenReturn(
                new AddressSnapshot(addressId, "Tran Thi B", "0909999999", "456 Nguyen Hue, HCM")
        );
        when(downstreamClient.reserveInventory(anyString(), anyList())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            return new InventoryReservationResponse(key, List.of(
                    new ReservedSkuSnapshot(
                            sku1, "SKU-001", "Ao Thun", "Size L",
                            new BigDecimal("100000.00"), 2, shop1, "Shop Mot"
                    )
            ));
        });
        when(downstreamClient.createPayment(any())).thenThrow(
                new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", "Payment down")
        );

        String payload = """
                {
                  "cartItemIds": ["%s"],
                  "addressId": "%s",
                  "idempotencyKey": "idem-pay-fail-001"
                }
                """.formatted(cartItem1, addressId);

        mockMvc.perform(post("/api/orders/checkout")
                        .with(user(userId).authorities(new SimpleGrantedAuthority("ORDER_CREATE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("SERVICE_UNAVAILABLE"));

        verify(downstreamClient, times(1)).releaseInventory(anyString());
        verify(downstreamClient, never()).emitOrderPlacedToCart(any());

        CheckoutRequestEntity checkout = checkoutRequestRepository.findByIdempotencyKey("idem-pay-fail-001")
                .orElseThrow();
        assertThat(checkout.getStatus()).isEqualTo(CheckoutStatus.FAILED);
        assertThat(checkout.getOrderId()).isNotNull();

        Order cancelledOrder = orderRepository.findByIdAndDeletedAtIsNull(checkout.getOrderId()).orElseThrow();
        assertThat(cancelledOrder.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        List<ShopOrder> cancelledShopOrders = shopOrderRepository.findByOrderId(cancelledOrder.getId());
        assertThat(cancelledShopOrders).isNotEmpty();
        assertThat(cancelledShopOrders).allMatch(so -> so.getStatus() == ShopOrderStatus.CANCELLED);
    }

    @Test
    void paymentResultEventCommitsOnSuccessAndIsIdempotent() throws Exception {
        Order order = createSampleOrder("user-1", OrderStatus.PENDING_PAYMENT, "shop-1",
                ShopOrderStatus.PENDING_PAYMENT, "res-order-1");

        String successPayload = """
                {
                  "orderId": "%s",
                  "paymentId": "pay-999",
                  "status": "SUCCEEDED",
                  "providerRef": "vnp-123",
                  "eventType": "PaymentSucceeded"
                }
                """.formatted(order.getId());

        // Missing service token -> 401
        mockMvc.perform(post("/api/orders/events/payment-result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(successPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        // Valid service token -> commits inventory and marks PAID / CONFIRMED
        mockMvc.perform(post("/api/orders/events/payment-result")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(successPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paymentId").value("pay-999"))
                .andExpect(jsonPath("$.shopOrders[0].status").value("CONFIRMED"));

        verify(downstreamClient, times(1)).commitInventory("res-order-1");

        // Idempotent replay does NOT re-commit
        mockMvc.perform(post("/api/orders/events/payment-result")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(successPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));

        verify(downstreamClient, times(1)).commitInventory("res-order-1");

        // Failure event on PENDING_PAYMENT order releases inventory
        Order failedOrder = createSampleOrder("user-1", OrderStatus.PENDING_PAYMENT, "shop-1",
                ShopOrderStatus.PENDING_PAYMENT, "res-order-2");
        String failPayload = """
                {
                  "orderId": "%s",
                  "paymentId": "pay-888",
                  "status": "EXPIRED",
                  "eventType": "PaymentExpired"
                }
                """.formatted(failedOrder.getId());

        mockMvc.perform(post("/api/orders/events/payment-result")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(failPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAYMENT_FAILED"))
                .andExpect(jsonPath("$.shopOrders[0].status").value("CANCELLED"));

        verify(downstreamClient, times(1)).releaseInventory("res-order-2");
    }

    @Test
    void paymentResultRejectsMismatchedPaymentIdAndMismatchedAmountWithConflict() throws Exception {
        Order order = createSampleOrder("user-1", OrderStatus.PENDING_PAYMENT, "shop-1",
                ShopOrderStatus.PENDING_PAYMENT, "res-mismatch-1");
        order.setPaymentId("pay-expected-1");
        orderRepository.save(order);

        String wrongPaymentIdPayload = """
                {
                  "orderId": "%s",
                  "paymentId": "pay-other-999",
                  "status": "SUCCEEDED",
                  "eventType": "PaymentSucceeded",
                  "amount": 200000.00
                }
                """.formatted(order.getId());

        mockMvc.perform(post("/api/orders/events/payment-result")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongPaymentIdPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        String wrongAmountPayload = """
                {
                  "orderId": "%s",
                  "paymentId": "pay-expected-1",
                  "status": "SUCCEEDED",
                  "eventType": "PaymentSucceeded",
                  "amount": 100000.00
                }
                """.formatted(order.getId());

        mockMvc.perform(post("/api/orders/events/payment-result")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongAmountPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        verify(downstreamClient, never()).commitInventory("res-mismatch-1");
        Order untouched = orderRepository.findByIdAndDeletedAtIsNull(order.getId()).orElseThrow();
        assertThat(untouched.getPaymentId()).isEqualTo("pay-expected-1");
        assertThat(untouched.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    @Test
    void paymentResultCommitConflictTransitionsPendingOrderToCancelled() throws Exception {
        Order order = createSampleOrder("user-1", OrderStatus.PENDING_PAYMENT, "shop-1",
                ShopOrderStatus.PENDING_PAYMENT, "res-commit-conflict");
        order.setPaymentId("pay-conflict-1");
        orderRepository.save(order);

        doThrow(new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Reservation expired"))
                .when(downstreamClient).commitInventory("res-commit-conflict");

        String successPayload = """
                {
                  "orderId": "%s",
                  "paymentId": "pay-conflict-1",
                  "status": "SUCCEEDED",
                  "eventType": "PaymentSucceeded",
                  "amount": 200000.00
                }
                """.formatted(order.getId());

        mockMvc.perform(post("/api/orders/events/payment-result")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(successPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        Order cancelledOrder = orderRepository.findByIdAndDeletedAtIsNull(order.getId()).orElseThrow();
        assertThat(cancelledOrder.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        List<ShopOrder> cancelledShopOrders = shopOrderRepository.findByOrderId(order.getId());
        assertThat(cancelledShopOrders).allMatch(so -> so.getStatus() == ShopOrderStatus.CANCELLED);
    }

    @Test
    void cancelOrderReleasesPendingRestocksPaidAndRejectsShippedOrder() throws Exception {
        Order pendingOrder = createSampleOrder("buyer-1", OrderStatus.PENDING_PAYMENT, "shop-1",
                ShopOrderStatus.PENDING_PAYMENT, "res-cancel-pending");

        mockMvc.perform(post("/api/orders/{orderId}/cancel", pendingOrder.getId())
                        .with(user("buyer-1").authorities(new SimpleGrantedAuthority("ORDER_CANCEL_SELF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.shopOrders[0].status").value("CANCELLED"));

        verify(downstreamClient, times(1)).releaseInventory("res-cancel-pending");
        verify(downstreamClient, never()).restockInventory("res-cancel-pending");

        Order paidOrder = createSampleOrder("buyer-1", OrderStatus.PAID, "shop-1",
                ShopOrderStatus.CONFIRMED, "res-cancel-paid");

        mockMvc.perform(post("/api/orders/{orderId}/cancel", paidOrder.getId())
                        .with(user("buyer-1").authorities(new SimpleGrantedAuthority("ORDER_CANCEL_SELF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.shopOrders[0].status").value("CANCELLED"));

        verify(downstreamClient, times(1)).restockInventory("res-cancel-paid");
        verify(downstreamClient, never()).releaseInventory("res-cancel-paid");

        Order shippedOrder = createSampleOrder("buyer-1", OrderStatus.PROCESSING, "shop-1",
                ShopOrderStatus.SHIPPED, "res-cancel-2");

        mockMvc.perform(post("/api/orders/{orderId}/cancel", shippedOrder.getId())
                        .with(user("buyer-1").authorities(new SimpleGrantedAuthority("ORDER_CANCEL_SELF"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        verify(downstreamClient, never()).releaseInventory("res-cancel-2");
        verify(downstreamClient, never()).restockInventory("res-cancel-2");
    }

    @Test
    void listAndGetOrdersEnforceOwnershipUnlessReadAll() throws Exception {
        Order order = createSampleOrder("owner-1", OrderStatus.PAID, "shop-1",
                ShopOrderStatus.CONFIRMED, "res-read-1");

        mockMvc.perform(get("/api/orders")
                        .with(user("owner-1").authorities(new SimpleGrantedAuthority("ORDER_READ_SELF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(order.getId()));

        // Another user with ORDER_READ_SELF gets 404
        mockMvc.perform(get("/api/orders/{orderId}", order.getId())
                        .with(user("other-user").authorities(new SimpleGrantedAuthority("ORDER_READ_SELF"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        // Admin/Support with ORDER_READ_ALL gets 200
        mockMvc.perform(get("/api/orders/{orderId}", order.getId())
                        .with(user("admin-1").authorities(new SimpleGrantedAuthority("ORDER_READ_ALL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(order.getId()));
    }

    @Test
    void sellerOrdersListAndStatusTransitionsUpdateParentOrder() throws Exception {
        String shopId = "shop-seller-1";
        Order order = createSampleOrder("buyer-9", OrderStatus.PAID, shopId,
                ShopOrderStatus.CONFIRMED, "res-seller-1");
        String shopOrderId = order.getShopOrders().get(0).getId();

        when(downstreamClient.getMyShop(any()))
                .thenReturn(new ShopMeResponse(shopId, "Seller Shop"));

        mockMvc.perform(get("/api/seller/orders")
                        .with(user("seller-1").authorities(new SimpleGrantedAuthority("SELLER_ORDER_READ_SELF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(shopOrderId));

        // Invalid transition CONFIRMED -> DELIVERED -> 409 CONFLICT
        mockMvc.perform(patch("/api/seller/orders/{shopOrderId}/status", shopOrderId)
                        .with(user("seller-1").authorities(new SimpleGrantedAuthority("SELLER_ORDER_MANAGE_SELF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // CONFIRMED -> PACKING -> parent PROCESSING
        mockMvc.perform(patch("/api/seller/orders/{shopOrderId}/status", shopOrderId)
                        .with(user("seller-1").authorities(new SimpleGrantedAuthority("SELLER_ORDER_MANAGE_SELF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PACKING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PACKING"));

        assertThat(orderRepository.findByIdAndDeletedAtIsNull(order.getId()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.PROCESSING);

        // PACKING -> SHIPPED -> parent PROCESSING
        mockMvc.perform(patch("/api/seller/orders/{shopOrderId}/status", shopOrderId)
                        .with(user("seller-1").authorities(new SimpleGrantedAuthority("SELLER_ORDER_MANAGE_SELF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHIPPED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"));

        // SHIPPED -> DELIVERED -> parent COMPLETED
        mockMvc.perform(patch("/api/seller/orders/{shopOrderId}/status", shopOrderId)
                        .with(user("seller-1").authorities(new SimpleGrantedAuthority("SELLER_ORDER_MANAGE_SELF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));

        assertThat(orderRepository.findByIdAndDeletedAtIsNull(order.getId()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.COMPLETED);
    }

    @Test
    void mixedDeliveredAndCancelledChildShopOrdersResolveParentToCompleted() throws Exception {
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        Order order = Order.builder()
                .id(UUID.randomUUID().toString())
                .userId("buyer-mixed")
                .status(OrderStatus.PROCESSING)
                .totalAmount(new BigDecimal("300000.00"))
                .shippingFee(new BigDecimal("0.00"))
                .discountAmount(new BigDecimal("0.00"))
                .shippingRecipientName("Buyer Mixed")
                .shippingRecipientPhone("0902222222")
                .shippingAddressText("789 Street, HCM")
                .reservationKey("res-mixed-1")
                .createdAt(now)
                .updatedAt(now)
                .build();

        ShopOrder deliveredShopOrder = ShopOrder.builder()
                .id(UUID.randomUUID().toString())
                .order(order)
                .shopId("shop-delivered")
                .shopName("Shop Delivered")
                .status(ShopOrderStatus.SHIPPED)
                .subtotalAmount(new BigDecimal("200000.00"))
                .createdAt(now)
                .updatedAt(now)
                .build();

        ShopOrder cancelledShopOrder = ShopOrder.builder()
                .id(UUID.randomUUID().toString())
                .order(order)
                .shopId("shop-cancelled")
                .shopName("Shop Cancelled")
                .status(ShopOrderStatus.CANCELLED)
                .subtotalAmount(new BigDecimal("100000.00"))
                .createdAt(now)
                .updatedAt(now)
                .build();

        order.getShopOrders().add(deliveredShopOrder);
        order.getShopOrders().add(cancelledShopOrder);
        orderRepository.save(order);

        when(downstreamClient.getMyShop(any()))
                .thenReturn(new ShopMeResponse("shop-delivered", "Shop Delivered"));

        mockMvc.perform(patch("/api/seller/orders/{shopOrderId}/status", deliveredShopOrder.getId())
                        .with(user("seller-delivered")
                                .authorities(new SimpleGrantedAuthority("SELLER_ORDER_MANAGE_SELF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));

        assertThat(orderRepository.findByIdAndDeletedAtIsNull(order.getId()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.COMPLETED);
    }

    private Order createSampleOrder(
            String userId,
            OrderStatus orderStatus,
            String shopId,
            ShopOrderStatus shopOrderStatus,
            String reservationKey
    ) {
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        Order order = Order.builder()
                .id(UUID.randomUUID().toString())
                .userId(userId)
                .status(orderStatus)
                .totalAmount(new BigDecimal("200000.00"))
                .shippingFee(new BigDecimal("0.00"))
                .discountAmount(new BigDecimal("0.00"))
                .shippingRecipientName("Buyer Name")
                .shippingRecipientPhone("0901111111")
                .shippingAddressText("123 Street, HCM")
                .reservationKey(reservationKey)
                .createdAt(now)
                .updatedAt(now)
                .build();

        ShopOrder shopOrder = ShopOrder.builder()
                .id(UUID.randomUUID().toString())
                .order(order)
                .shopId(shopId)
                .shopName("Test Shop")
                .status(shopOrderStatus)
                .subtotalAmount(new BigDecimal("200000.00"))
                .createdAt(now)
                .updatedAt(now)
                .build();

        OrderItem item = OrderItem.builder()
                .id(UUID.randomUUID().toString())
                .shopOrder(shopOrder)
                .skuId(UUID.randomUUID().toString())
                .skuCode("SKU-TEST-1")
                .productName("Test Product")
                .variantDescription("Default")
                .unitPrice(new BigDecimal("100000.00"))
                .quantity(2)
                .lineTotal(new BigDecimal("200000.00"))
                .discountAmount(new BigDecimal("0.00"))
                .build();

        shopOrder.getItems().add(item);
        order.getShopOrders().add(shopOrder);
        return orderRepository.save(order);
    }
}
