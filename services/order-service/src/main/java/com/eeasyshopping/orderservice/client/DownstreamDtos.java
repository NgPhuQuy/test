package com.eeasyshopping.orderservice.client;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class DownstreamDtos {

    private DownstreamDtos() {
    }

    public record CartSelectedItem(
            String cartItemId,
            String skuId,
            Integer quantity,
            Long version
    ) {
    }

    public record AddressSnapshot(
            String id,
            String recipientName,
            String recipientPhone,
            String fullAddress
    ) {
    }

    public record ReservationItemRequest(
            String skuId,
            Integer quantity
    ) {
    }

    public record InventoryReservationRequest(
            String idempotencyKey,
            List<ReservationItemRequest> items,
            Integer ttlMinutes
    ) {
    }

    public record ReservedSkuSnapshot(
            String skuId,
            String skuCode,
            String productName,
            String variantDescription,
            BigDecimal unitPrice,
            Integer quantity,
            String shopId,
            String shopName
    ) {
    }

    public record InventoryReservationResponse(
            String reservationKey,
            List<ReservedSkuSnapshot> items
    ) {
    }

    public record CreatePaymentRequest(
            String orderId,
            String userId,
            BigDecimal amount,
            String idempotencyKey,
            String providerCode
    ) {
    }

    public record CreatePaymentResponse(
            String paymentId,
            String paymentUrl,
            String status
    ) {
    }

    public record ShopMeResponse(
            String id,
            String name
    ) {
    }

    public record PurchasedItem(
            String cartItemId,
            String skuId,
            Integer quantity,
            Long version
    ) {
    }

    public record OrderPlacedEvent(
            String orderId,
            String userId,
            List<PurchasedItem> purchasedItems
    ) {
    }

    public record NotificationEventPayload(
            String eventType,
            String userId,
            String orderId,
            String shopOrderId,
            String status,
            String title,
            String content,
            Map<String, Object> metadata
    ) {
    }

    public record AuditEventPayload(
            String eventType,
            String actorId,
            String actorRole,
            String action,
            String targetType,
            String targetId,
            String result,
            String correlationId,
            String sourceService,
            Map<String, Object> metadata,
            LocalDateTime occurredAt
    ) {
    }
}
