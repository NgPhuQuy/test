package com.eeasyshopping.orderservice.client;

import com.eeasyshopping.orderservice.client.DownstreamDtos.AddressSnapshot;
import com.eeasyshopping.orderservice.client.DownstreamDtos.AuditEventPayload;
import com.eeasyshopping.orderservice.client.DownstreamDtos.CartSelectedItem;
import com.eeasyshopping.orderservice.client.DownstreamDtos.CreatePaymentRequest;
import com.eeasyshopping.orderservice.client.DownstreamDtos.CreatePaymentResponse;
import com.eeasyshopping.orderservice.client.DownstreamDtos.InventoryReservationRequest;
import com.eeasyshopping.orderservice.client.DownstreamDtos.InventoryReservationResponse;
import com.eeasyshopping.orderservice.client.DownstreamDtos.NotificationEventPayload;
import com.eeasyshopping.orderservice.client.DownstreamDtos.OrderPlacedEvent;
import com.eeasyshopping.orderservice.client.DownstreamDtos.ReservationItemRequest;
import com.eeasyshopping.orderservice.client.DownstreamDtos.ReservedSkuSnapshot;
import com.eeasyshopping.orderservice.client.DownstreamDtos.ShopMeResponse;
import com.eeasyshopping.orderservice.common.ApiException;
import com.eeasyshopping.orderservice.security.CorrelationIdFilter;
import com.eeasyshopping.orderservice.security.JwtAndServiceAuthFilter;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

@Service
public class DownstreamClient {

    private static final Logger LOG = LoggerFactory.getLogger(DownstreamClient.class);

    private final RestClient restClient;
    private final String authUrl;
    private final String shopUrl;
    private final String cartUrl;
    private final String paymentUrl;
    private final String notificationUrl;
    private final String auditUrl;
    private final String serviceToken;
    private final String correlationHeader;
    private final int reservationTtlMinutes;

    public DownstreamClient(
            RestClient.Builder restClientBuilder,
            @Value("${app.services.auth-url:http://localhost:8081}") String authUrl,
            @Value("${app.services.shop-url:http://localhost:8082}") String shopUrl,
            @Value("${app.services.cart-url:http://localhost:8083}") String cartUrl,
            @Value("${app.services.payment-url:http://localhost:8085}") String paymentUrl,
            @Value("${app.services.notification-url:http://localhost:8086}") String notificationUrl,
            @Value("${app.services.audit-url:http://localhost:8087}") String auditUrl,
            @Value("${app.service-auth.token:}") String serviceToken,
            @Value("${app.correlation.header:X-Correlation-Id}") String correlationHeader,
            @Value("${app.reservation.ttl-minutes:15}") int reservationTtlMinutes
    ) {
        this.restClient = restClientBuilder.build();
        this.authUrl = trimTrailingSlash(authUrl);
        this.shopUrl = trimTrailingSlash(shopUrl);
        this.cartUrl = trimTrailingSlash(cartUrl);
        this.paymentUrl = trimTrailingSlash(paymentUrl);
        this.notificationUrl = trimTrailingSlash(notificationUrl);
        this.auditUrl = trimTrailingSlash(auditUrl);
        this.serviceToken = serviceToken;
        this.correlationHeader = correlationHeader;
        this.reservationTtlMinutes = reservationTtlMinutes;
    }

    public List<CartSelectedItem> getSelectedCartItems(String userId, List<String> cartItemIds) {
        String uri = UriComponentsBuilder
                .fromUriString(cartUrl + "/api/cart/users/{userId}/selected-items")
                .queryParam("ids", String.join(",", cartItemIds))
                .buildAndExpand(userId)
                .toUriString();
        try {
            JsonNode root = restClient.get()
                    .uri(uri)
                    .headers(this::applyServiceHeaders)
                    .retrieve()
                    .body(JsonNode.class);
            if (root == null) {
                return List.of();
            }
            JsonNode arrayNode = root.isArray() ? root : root.get("items");
            if (arrayNode == null || !arrayNode.isArray()) {
                return List.of();
            }
            List<CartSelectedItem> items = new ArrayList<>();
            for (JsonNode node : arrayNode) {
                String cartItemId = firstText(node, "cartItemId", "id");
                String skuId = firstText(node, "skuId");
                Integer quantity = node.hasNonNull("quantity") ? node.get("quantity").asInt() : null;
                Long version = node.hasNonNull("version") ? node.get("version").asLong() : null;
                if (cartItemId != null && skuId != null && quantity != null) {
                    items.add(new CartSelectedItem(cartItemId, skuId, quantity, version));
                }
            }
            return items;
        } catch (RestClientResponseException ex) {
            throw mapDownstreamError("cart-service", ex);
        } catch (Exception ex) {
            LOG.error("Failed to call cart-service selected-items", ex);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Dịch vụ giỏ hàng tạm thời không khả dụng.");
        }
    }

    public AddressSnapshot getUserAddress(String userId, String addressId) {
        String uri = UriComponentsBuilder
                .fromUriString(authUrl + "/api/users/{userId}/addresses/{addressId}")
                .buildAndExpand(userId, addressId)
                .toUriString();
        try {
            JsonNode node = restClient.get()
                    .uri(uri)
                    .headers(this::applyServiceHeaders)
                    .retrieve()
                    .body(JsonNode.class);
            if (node == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy địa chỉ giao hàng.");
            }
            String recipientName = firstText(node, "recipientName", "fullName", "name");
            String recipientPhone = firstText(node, "recipientPhone", "phone", "phoneNumber");
            String fullAddress = firstText(node, "fullAddress", "addressText", "address");
            if (fullAddress == null || fullAddress.isBlank()) {
                fullAddress = joinAddressParts(node);
            }
            if (recipientName == null || recipientPhone == null || fullAddress == null || fullAddress.isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                        "Thông tin địa chỉ giao hàng không đầy đủ.");
            }
            return new AddressSnapshot(firstText(node, "id"), recipientName, recipientPhone, fullAddress);
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            throw mapDownstreamError("auth-service", ex);
        } catch (Exception ex) {
            LOG.error("Failed to call auth-service address lookup", ex);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Dịch vụ xác thực/địa chỉ tạm thời không khả dụng.");
        }
    }

    public InventoryReservationResponse reserveInventory(
            String reservationKey,
            List<ReservationItemRequest> items
    ) {
        String uri = shopUrl + "/api/inventory/reservations";
        InventoryReservationRequest body = new InventoryReservationRequest(
                reservationKey,
                items,
                reservationTtlMinutes
        );
        try {
            JsonNode root = restClient.post()
                    .uri(uri)
                    .headers(this::applyServiceHeaders)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            if (root == null) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                        "Không nhận được phản hồi giữ tồn kho từ shop-service.");
            }
            String resolvedKey = firstText(root, "reservationKey", "idempotencyKey", "id");
            if (resolvedKey == null || resolvedKey.isBlank()) {
                resolvedKey = reservationKey;
            }
            JsonNode arrayNode = root.isArray() ? root : root.get("items");
            List<ReservedSkuSnapshot> snapshots = new ArrayList<>();
            if (arrayNode != null && arrayNode.isArray()) {
                for (JsonNode item : arrayNode) {
                    snapshots.add(new ReservedSkuSnapshot(
                            firstText(item, "skuId"),
                            firstText(item, "skuCode"),
                            firstText(item, "productName"),
                            firstText(item, "variantDescription"),
                            item.hasNonNull("unitPrice") ? new BigDecimal(item.get("unitPrice").asText()) : null,
                            item.hasNonNull("quantity") ? item.get("quantity").asInt() : null,
                            firstText(item, "shopId"),
                            firstText(item, "shopName")
                    ));
                }
            }
            return new InventoryReservationResponse(resolvedKey, snapshots);
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            throw mapDownstreamError("shop-service", ex);
        } catch (Exception ex) {
            LOG.error("Failed to reserve inventory on shop-service", ex);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Dịch vụ cửa hàng/tồn kho tạm thời không khả dụng.");
        }
    }

    public void releaseInventory(String reservationKey) {
        String uri = UriComponentsBuilder
                .fromUriString(shopUrl + "/api/inventory/reservations/{reservationKey}/release")
                .buildAndExpand(reservationKey)
                .toUriString();
        try {
            restClient.post()
                    .uri(uri)
                    .headers(this::applyServiceHeaders)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw mapDownstreamError("shop-service", ex);
        } catch (Exception ex) {
            LOG.error("Failed to release inventory reservation {}", reservationKey, ex);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Không thể hoàn trả giữ chỗ tồn kho trên shop-service.");
        }
    }

    public void commitInventory(String reservationKey) {
        String uri = UriComponentsBuilder
                .fromUriString(shopUrl + "/api/inventory/reservations/{reservationKey}/commit")
                .buildAndExpand(reservationKey)
                .toUriString();
        try {
            restClient.post()
                    .uri(uri)
                    .headers(this::applyServiceHeaders)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw mapDownstreamError("shop-service", ex);
        } catch (Exception ex) {
            LOG.error("Failed to commit inventory reservation {}", reservationKey, ex);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Không thể xác nhận trừ tồn kho trên shop-service.");
        }
    }

    public void restockInventory(String reservationKey) {
        String uri = UriComponentsBuilder
                .fromUriString(shopUrl + "/api/inventory/reservations/{reservationKey}/restock")
                .buildAndExpand(reservationKey)
                .toUriString();
        try {
            restClient.post()
                    .uri(uri)
                    .headers(this::applyServiceHeaders)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw mapDownstreamError("shop-service", ex);
        } catch (Exception ex) {
            LOG.error("Failed to restock inventory reservation {}", reservationKey, ex);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Không thể hoàn nhập tồn kho trên shop-service.");
        }
    }

    public CreatePaymentResponse createPayment(CreatePaymentRequest request) {
        String uri = paymentUrl + "/api/payments";
        try {
            JsonNode root = restClient.post()
                    .uri(uri)
                    .headers(this::applyServiceHeaders)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(JsonNode.class);
            if (root == null) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                        "Không nhận được phản hồi từ dịch vụ thanh toán.");
            }
            String paymentId = firstText(root, "paymentId", "id");
            String paymentUrlValue = firstText(root, "paymentUrl", "checkoutUrl", "url");
            String status = firstText(root, "status");
            return new CreatePaymentResponse(paymentId, paymentUrlValue, status);
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            throw mapDownstreamError("payment-service", ex);
        } catch (Exception ex) {
            LOG.error("Failed to create payment for order {}", request.orderId(), ex);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Dịch vụ thanh toán tạm thời không khả dụng.");
        }
    }

    public ShopMeResponse getMyShop(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Thiếu Authorization token.");
        }
        String uri = shopUrl + "/api/shops/me";
        try {
            JsonNode root = restClient.get()
                    .uri(uri)
                    .headers(headers -> {
                        headers.set(HttpHeaders.AUTHORIZATION, authorizationHeader);
                        headers.set(correlationHeader, currentCorrelationId());
                    })
                    .retrieve()
                    .body(JsonNode.class);
            if (root == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy cửa hàng của người bán.");
            }
            String shopId = firstText(root, "id", "shopId");
            String shopName = firstText(root, "name", "shopName");
            if (shopId == null || shopId.isBlank()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy cửa hàng của người bán.");
            }
            return new ShopMeResponse(shopId, shopName);
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            throw mapDownstreamError("shop-service", ex);
        } catch (Exception ex) {
            LOG.error("Failed to resolve seller shop from shop-service", ex);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Dịch vụ cửa hàng tạm thời không khả dụng.");
        }
    }

    public void emitOrderPlacedToCart(OrderPlacedEvent event) {
        try {
            restClient.post()
                    .uri(cartUrl + "/api/cart/events/order-placed")
                    .headers(this::applyServiceHeaders)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(event)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            LOG.warn("Best-effort OrderPlaced event to cart-service failed for order {}", event.orderId(), ex);
        }
    }

    public void emitNotification(NotificationEventPayload payload) {
        try {
            restClient.post()
                    .uri(notificationUrl + "/api/notifications/events")
                    .headers(this::applyServiceHeaders)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            LOG.warn("Best-effort notification event {} failed for order {}",
                    payload.eventType(), payload.orderId(), ex);
        }
    }

    public void emitAudit(AuditEventPayload payload) {
        try {
            restClient.post()
                    .uri(auditUrl + "/api/audit/events")
                    .headers(this::applyServiceHeaders)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            LOG.warn("Best-effort audit event {} failed for target {}",
                    payload.eventType(), payload.targetId(), ex);
        }
    }

    private void applyServiceHeaders(HttpHeaders headers) {
        headers.set(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, serviceToken);
        headers.set(correlationHeader, currentCorrelationId());
    }

    private String currentCorrelationId() {
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId == null || correlationId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return correlationId;
    }

    private ApiException mapDownstreamError(String serviceName, RestClientResponseException ex) {
        int code = ex.getStatusCode().value();
        if (code == 400) {
            return new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                    "Yêu cầu gửi tới " + serviceName + " không hợp lệ.");
        }
        if (code == 401) {
            return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "Xác thực tới " + serviceName + " thất bại.");
        }
        if (code == 403) {
            return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Không có quyền truy cập tài nguyên tại " + serviceName + ".");
        }
        if (code == 404) {
            return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                    "Không tìm thấy dữ liệu từ " + serviceName + ".");
        }
        if (code == 409) {
            return new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Xung đột dữ liệu hoặc tồn kho tại " + serviceName + ".");
        }
        if (code == 422) {
            return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "UNPROCESSABLE_ENTITY",
                    "Không thể xử lý dữ liệu tại " + serviceName + ".");
        }
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                "Dịch vụ " + serviceName + " gặp lỗi (" + code + ").");
    }

    private String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            if (node.hasNonNull(field)) {
                String value = node.get(field).asText();
                if (!value.isBlank()) {
                    return value;
                }
            }
        }
        return null;
    }

    private String joinAddressParts(JsonNode node) {
        List<String> parts = new ArrayList<>();
        for (String field : List.of("addressLine", "street", "ward", "district", "province", "city")) {
            if (node.hasNonNull(field)) {
                String val = node.get(field).asText().trim();
                if (!val.isEmpty()) {
                    parts.add(val);
                }
            }
        }
        return String.join(", ", parts);
    }

    private String trimTrailingSlash(String url) {
        if (url != null && url.endsWith("/")) {
            return url.substring(0, url.length() - 1);
        }
        return url;
    }
}
