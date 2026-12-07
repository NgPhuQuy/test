package com.eeasyshopping.orderservice.service;

import com.eeasyshopping.orderservice.client.DownstreamClient;
import com.eeasyshopping.orderservice.client.DownstreamDtos.AddressSnapshot;
import com.eeasyshopping.orderservice.client.DownstreamDtos.AuditEventPayload;
import com.eeasyshopping.orderservice.client.DownstreamDtos.CartSelectedItem;
import com.eeasyshopping.orderservice.client.DownstreamDtos.CreatePaymentRequest;
import com.eeasyshopping.orderservice.client.DownstreamDtos.CreatePaymentResponse;
import com.eeasyshopping.orderservice.client.DownstreamDtos.InventoryReservationResponse;
import com.eeasyshopping.orderservice.client.DownstreamDtos.NotificationEventPayload;
import com.eeasyshopping.orderservice.client.DownstreamDtos.OrderPlacedEvent;
import com.eeasyshopping.orderservice.client.DownstreamDtos.PurchasedItem;
import com.eeasyshopping.orderservice.client.DownstreamDtos.ReservationItemRequest;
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
import com.eeasyshopping.orderservice.dto.CheckoutRequest;
import com.eeasyshopping.orderservice.dto.OrderResponse;
import com.eeasyshopping.orderservice.dto.PaymentResultEventRequest;
import com.eeasyshopping.orderservice.dto.ShopOrderResponse;
import com.eeasyshopping.orderservice.repository.CheckoutRequestRepository;
import com.eeasyshopping.orderservice.repository.OrderRepository;
import com.eeasyshopping.orderservice.repository.ShopOrderRepository;
import com.eeasyshopping.orderservice.security.CorrelationIdFilter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderService {

    private static final Logger LOG = LoggerFactory.getLogger(OrderService.class);
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final CheckoutRequestRepository checkoutRequestRepository;
    private final OrderRepository orderRepository;
    private final ShopOrderRepository shopOrderRepository;
    private final DownstreamClient downstreamClient;
    private final OrderMapper orderMapper;
    private final TransactionTemplate txTemplate;
    private final TransactionTemplate readOnlyTxTemplate;

    public OrderService(
            CheckoutRequestRepository checkoutRequestRepository,
            OrderRepository orderRepository,
            ShopOrderRepository shopOrderRepository,
            DownstreamClient downstreamClient,
            OrderMapper orderMapper,
            PlatformTransactionManager transactionManager
    ) {
        this.checkoutRequestRepository = checkoutRequestRepository;
        this.orderRepository = orderRepository;
        this.shopOrderRepository = shopOrderRepository;
        this.downstreamClient = downstreamClient;
        this.orderMapper = orderMapper;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTxTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTxTemplate.setReadOnly(true);
    }

    public record CheckoutResult(OrderResponse response, boolean created) {
    }

    public CheckoutResult checkout(String userId, CheckoutRequest request, String headerIdempotencyKey) {
        String idempotencyKey = resolveIdempotencyKey(request.idempotencyKey(), headerIdempotencyKey);
        List<String> requestedCartItemIds = request.cartItemIds().stream()
                .map(String::trim)
                .distinct()
                .toList();

        CheckoutInitResult initResult = beginOrReplayCheckout(userId, idempotencyKey);
        if (initResult.replayOrder() != null) {
            return new CheckoutResult(initResult.replayOrder(), false);
        }

        String checkoutId = initResult.checkoutId();
        String orderId = UUID.randomUUID().toString();
        String reservationKey = "res-" + orderId;
        boolean orderPersisted = false;

        try {
            List<CartSelectedItem> selectedItems = downstreamClient.getSelectedCartItems(userId, requestedCartItemIds);
            validateSelectedCartItems(requestedCartItemIds, selectedItems);

            AddressSnapshot address = downstreamClient.getUserAddress(userId, request.addressId().trim());

            List<ReservationItemRequest> reservationItems = buildReservationItems(selectedItems);
            InventoryReservationResponse reservation = downstreamClient.reserveInventory(
                    reservationKey,
                    reservationItems
            );
            if (reservation.items() == null || reservation.items().isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                        "Không có sản phẩm hợp lệ được giữ tồn kho.");
            }
            String effectiveReservationKey = reservation.reservationKey() != null
                    && !reservation.reservationKey().isBlank()
                    ? reservation.reservationKey()
                    : reservationKey;

            Order persistedOrder = persistPendingOrder(
                    checkoutId,
                    orderId,
                    userId,
                    effectiveReservationKey,
                    address,
                    selectedItems,
                    reservation.items()
            );
            orderPersisted = true;

            String providerCode = resolveProviderCode(request.paymentMethod());
            CreatePaymentResponse paymentResponse;
            try {
                paymentResponse = downstreamClient.createPayment(new CreatePaymentRequest(
                        persistedOrder.getId(),
                        userId,
                        persistedOrder.getTotalAmount(),
                        "pay-" + persistedOrder.getId(),
                        providerCode
                ));
            } catch (Exception paymentEx) {
                LOG.error("Payment creation failed for order {}, compensating inventory {}",
                        persistedOrder.getId(), effectiveReservationKey, paymentEx);
                safeReleaseInventory(effectiveReservationKey);
                markCheckoutAndOrderFailed(checkoutId, persistedOrder.getId());
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                        "Không thể khởi tạo thanh toán, đơn hàng đã được hủy và hoàn trả tồn kho.");
            }

            OrderResponse finalResponse;
            try {
                finalResponse = completeCheckoutAndOrder(
                        checkoutId,
                        persistedOrder.getId(),
                        paymentResponse.paymentId(),
                        paymentResponse.paymentUrl()
                );
            } catch (Exception completeEx) {
                LOG.error("Completing checkout {} for order {} failed, compensating inventory {}",
                        checkoutId, persistedOrder.getId(), effectiveReservationKey, completeEx);
                safeReleaseInventory(effectiveReservationKey);
                markCheckoutAndOrderFailed(checkoutId, persistedOrder.getId());
                throw completeEx;
            }

            emitOrderPlacedEvents(userId, finalResponse, selectedItems);
            return new CheckoutResult(finalResponse, true);
        } catch (ApiException ex) {
            if (!orderPersisted) {
                markCheckoutFailed(checkoutId);
            }
            throw ex;
        } catch (Exception ex) {
            if (!orderPersisted) {
                markCheckoutFailed(checkoutId);
            }
            LOG.error("Unexpected error during checkout for user {}", userId, ex);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR",
                    "Lỗi xử lý đặt hàng.");
        }
    }

    public List<OrderResponse> listMyOrders(String userId) {
        return readOnlyTxTemplate.execute(status ->
                orderRepository.findByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(userId).stream()
                        .map(orderMapper::toOrderResponse)
                        .toList()
        );
    }

    public OrderResponse getOrder(String orderId, String callerUserId, boolean canReadAll) {
        return readOnlyTxTemplate.execute(status -> {
            Order order = orderRepository.findByIdAndDeletedAtIsNull(orderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                            "Không tìm thấy đơn hàng."));
            if (!canReadAll && !order.getUserId().equals(callerUserId)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đơn hàng.");
            }
            return orderMapper.toOrderResponse(order);
        });
    }

    public OrderResponse cancelOrder(String orderId, String userId) {
        record CancelSnapshot(String reservationKey, OrderStatus status) {
        }

        CancelSnapshot snapshot = readOnlyTxTemplate.execute(status -> {
            Order order = orderRepository.findByIdAndDeletedAtIsNull(orderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                            "Không tìm thấy đơn hàng."));
            if (!order.getUserId().equals(userId)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đơn hàng.");
            }
            ensureOrderCancellable(order);
            return new CancelSnapshot(order.getReservationKey(), order.getStatus());
        });

        if (snapshot.status() == OrderStatus.PENDING_PAYMENT) {
            downstreamClient.releaseInventory(snapshot.reservationKey());
        } else if (snapshot.status() == OrderStatus.PAID) {
            downstreamClient.restockInventory(snapshot.reservationKey());
        }

        OrderResponse cancelled = txTemplate.execute(status -> {
            Order order = orderRepository.findByIdForUpdate(orderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                            "Không tìm thấy đơn hàng."));
            if (!order.getUserId().equals(userId)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy đơn hàng.");
            }
            ensureOrderCancellable(order);
            if (order.getStatus() != snapshot.status()) {
                throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                        "Trạng thái đơn hàng đã thay đổi, vui lòng thử lại.");
            }
            LocalDateTime now = nowVn();
            order.setStatus(OrderStatus.CANCELLED);
            order.setUpdatedAt(now);
            for (ShopOrder shopOrder : order.getShopOrders()) {
                shopOrder.setStatus(ShopOrderStatus.CANCELLED);
                shopOrder.setUpdatedAt(now);
            }
            orderRepository.save(order);
            return orderMapper.toOrderResponse(order);
        });

        emitNotificationBestEffort(
                "OrderCancelled",
                userId,
                orderId,
                null,
                OrderStatus.CANCELLED.name(),
                "Đơn hàng đã bị hủy",
                "Đơn hàng " + orderId + " đã được hủy theo yêu cầu.",
                Map.of("orderId", orderId)
        );
        emitAuditBestEffort(
                "OrderCancelled",
                userId,
                "CUSTOMER",
                "CANCEL_ORDER",
                "ORDER",
                orderId,
                "SUCCESS",
                Map.of("orderId", orderId)
        );
        return cancelled;
    }

    public List<ShopOrderResponse> listSellerOrders(String authorizationHeader) {
        ShopMeResponse shop = downstreamClient.getMyShop(authorizationHeader);
        return readOnlyTxTemplate.execute(status ->
                shopOrderRepository.findByShopIdAndOrderNotDeletedOrderByCreatedAtDesc(shop.id()).stream()
                        .map(orderMapper::toShopOrderResponse)
                        .toList()
        );
    }

    public ShopOrderResponse updateSellerOrderStatus(
            String shopOrderId,
            String rawStatus,
            String authorizationHeader,
            String sellerUserId
    ) {
        ShopOrderStatus targetStatus = parseSellerTargetStatus(rawStatus);
        ShopMeResponse shop = downstreamClient.getMyShop(authorizationHeader);

        record UpdateOutcome(ShopOrderResponse response, String buyerUserId, String orderStatus) {
        }

        UpdateOutcome outcome = txTemplate.execute(status -> {
            ShopOrder shopOrder = shopOrderRepository.findByIdAndOrderNotDeleted(shopOrderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                            "Không tìm thấy đơn hàng của cửa hàng."));
            if (!shopOrder.getShopId().equals(shop.id())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                        "Bạn không có quyền cập nhật đơn hàng của cửa hàng khác.");
            }
            if (!shopOrder.getStatus().canTransitionTo(targetStatus)) {
                throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                        "Không thể chuyển trạng thái từ " + shopOrder.getStatus() + " sang " + targetStatus + ".");
            }

            LocalDateTime now = nowVn();
            shopOrder.setStatus(targetStatus);
            shopOrder.setUpdatedAt(now);

            Order parentOrder = shopOrder.getOrder();
            updateParentOrderStatusFromChildren(parentOrder, now);
            orderRepository.save(parentOrder);

            return new UpdateOutcome(
                    orderMapper.toShopOrderResponse(shopOrder),
                    parentOrder.getUserId(),
                    parentOrder.getStatus().name()
            );
        });

        emitNotificationBestEffort(
                "SellerOrderStatusChanged",
                outcome.buyerUserId(),
                outcome.response().orderId(),
                shopOrderId,
                targetStatus.name(),
                "Cập nhật trạng thái đơn hàng",
                "Đơn hàng từ cửa hàng " + outcome.response().shopName()
                        + " đã chuyển sang trạng thái " + targetStatus.name() + ".",
                Map.of(
                        "orderId", outcome.response().orderId(),
                        "shopOrderId", shopOrderId,
                        "shopOrderStatus", targetStatus.name(),
                        "orderStatus", outcome.orderStatus()
                )
        );
        emitAuditBestEffort(
                "SellerOrderStatusChanged",
                sellerUserId,
                "SELLER",
                "UPDATE_SHOP_ORDER_STATUS",
                "SHOP_ORDER",
                shopOrderId,
                "SUCCESS",
                Map.of(
                        "orderId", outcome.response().orderId(),
                        "shopId", shop.id(),
                        "targetStatus", targetStatus.name(),
                        "orderStatus", outcome.orderStatus()
                )
        );
        return outcome.response();
    }

    public OrderResponse handlePaymentResult(PaymentResultEventRequest request) {
        Boolean succeeded = parsePaymentOutcome(request.status(), request.eventType());
        if (succeeded == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                    "Trạng thái hoặc loại sự kiện thanh toán không hợp lệ.");
        }

        Order snapshot = readOnlyTxTemplate.execute(status ->
                orderRepository.findByIdAndDeletedAtIsNull(request.orderId())
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                                "Không tìm thấy đơn hàng."))
        );
        validatePaymentResultMatch(snapshot, request);

        if (snapshot.getStatus() != OrderStatus.PENDING_PAYMENT) {
            return readOnlyTxTemplate.execute(status ->
                    orderRepository.findByIdAndDeletedAtIsNull(request.orderId())
                            .map(orderMapper::toOrderResponse)
                            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                                    "Không tìm thấy đơn hàng."))
            );
        }

        if (succeeded) {
            try {
                downstreamClient.commitInventory(snapshot.getReservationKey());
            } catch (ApiException ex) {
                if (ex.getStatus() == HttpStatus.CONFLICT) {
                    cancelOrderDueToInventoryConflict(request.orderId());
                }
                throw ex;
            }
        } else {
            downstreamClient.releaseInventory(snapshot.getReservationKey());
        }

        record PaymentTransition(OrderResponse response, boolean applied) {
        }

        PaymentTransition transition = txTemplate.execute(status -> {
            Order order = orderRepository.findByIdForUpdate(request.orderId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                            "Không tìm thấy đơn hàng."));
            validatePaymentResultMatch(order, request);
            if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
                return new PaymentTransition(orderMapper.toOrderResponse(order), false);
            }
            LocalDateTime now = nowVn();
            if ((order.getPaymentId() == null || order.getPaymentId().isBlank())
                    && request.paymentId() != null && !request.paymentId().isBlank()) {
                order.setPaymentId(request.paymentId());
            }
            if (succeeded) {
                order.setStatus(OrderStatus.PAID);
                for (ShopOrder shopOrder : order.getShopOrders()) {
                    shopOrder.setStatus(ShopOrderStatus.CONFIRMED);
                    shopOrder.setUpdatedAt(now);
                }
            } else {
                order.setStatus(OrderStatus.PAYMENT_FAILED);
                for (ShopOrder shopOrder : order.getShopOrders()) {
                    shopOrder.setStatus(ShopOrderStatus.CANCELLED);
                    shopOrder.setUpdatedAt(now);
                }
            }
            order.setUpdatedAt(now);
            orderRepository.save(order);
            return new PaymentTransition(orderMapper.toOrderResponse(order), true);
        });

        if (transition.applied()) {
            String eventName = succeeded ? "OrderPaymentSucceeded" : "OrderPaymentFailed";
            String title = succeeded ? "Thanh toán thành công" : "Thanh toán thất bại";
            String message = succeeded
                    ? "Đơn hàng " + request.orderId() + " đã được thanh toán thành công."
                    : "Thanh toán cho đơn hàng " + request.orderId() + " thất bại hoặc đã hết hạn.";
            emitNotificationBestEffort(
                    eventName,
                    transition.response().userId(),
                    request.orderId(),
                    null,
                    transition.response().status(),
                    title,
                    message,
                    Map.of(
                            "orderId", request.orderId(),
                            "paymentId", request.paymentId() == null ? "" : request.paymentId(),
                            "providerRef", request.providerRef() == null ? "" : request.providerRef()
                    )
            );
            emitAuditBestEffort(
                    eventName,
                    transition.response().userId(),
                    "SYSTEM",
                    succeeded ? "CONFIRM_PAYMENT" : "FAIL_PAYMENT",
                    "ORDER",
                    request.orderId(),
                    "SUCCESS",
                    Map.of(
                            "paymentId", request.paymentId() == null ? "" : request.paymentId(),
                            "status", transition.response().status()
                    )
            );
        }
        return transition.response();
    }

    private record CheckoutInitResult(String checkoutId, OrderResponse replayOrder) {
    }

    private CheckoutInitResult beginOrReplayCheckout(String userId, String idempotencyKey) {
        try {
            return txTemplate.execute(status -> {
                Optional<CheckoutRequestEntity> existingOpt =
                        checkoutRequestRepository.findByIdempotencyKeyForUpdate(idempotencyKey);
                if (existingOpt.isPresent()) {
                    CheckoutRequestEntity existing = existingOpt.get();
                    if (!existing.getUserId().equals(userId)) {
                        throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                                "Idempotency key đã được sử dụng.");
                    }
                    if (existing.getStatus() == CheckoutStatus.COMPLETED && existing.getOrderId() != null) {
                        Order existingOrder = orderRepository.findByIdAndDeletedAtIsNull(existing.getOrderId())
                                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                                        "Không tìm thấy đơn hàng tương ứng với yêu cầu checkout."));
                        return new CheckoutInitResult(existing.getId(), orderMapper.toOrderResponse(existingOrder));
                    }
                    if (existing.getStatus() == CheckoutStatus.IN_PROGRESS) {
                        throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                                "Yêu cầu thanh toán đang được xử lý.");
                    }
                    existing.setStatus(CheckoutStatus.IN_PROGRESS);
                    existing.setOrderId(null);
                    existing.setUpdatedAt(nowVn());
                    checkoutRequestRepository.save(existing);
                    return new CheckoutInitResult(existing.getId(), null);
                }

                LocalDateTime now = nowVn();
                CheckoutRequestEntity entity = CheckoutRequestEntity.builder()
                        .id(UUID.randomUUID().toString())
                        .userId(userId)
                        .idempotencyKey(idempotencyKey)
                        .status(CheckoutStatus.IN_PROGRESS)
                        .createdAt(now)
                        .updatedAt(now)
                        .build();
                checkoutRequestRepository.save(entity);
                return new CheckoutInitResult(entity.getId(), null);
            });
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Idempotency key đang được xử lý đồng thời.");
        }
    }

    private Order persistPendingOrder(
            String checkoutId,
            String orderId,
            String userId,
            String reservationKey,
            AddressSnapshot address,
            List<CartSelectedItem> cartItems,
            List<ReservedSkuSnapshot> reservedItems
    ) {
        return txTemplate.execute(status -> {
            LocalDateTime now = nowVn();
            Map<String, CartSelectedItem> cartBySku = new LinkedHashMap<>();
            for (CartSelectedItem item : cartItems) {
                cartBySku.putIfAbsent(item.skuId(), item);
            }

            Map<String, List<ReservedSkuSnapshot>> byShop = new LinkedHashMap<>();
            for (ReservedSkuSnapshot sku : reservedItems) {
                byShop.computeIfAbsent(sku.shopId(), k -> new ArrayList<>()).add(sku);
            }

            Order order = Order.builder()
                    .id(orderId)
                    .userId(userId)
                    .status(OrderStatus.PENDING_PAYMENT)
                    .totalAmount(ZERO_MONEY)
                    .shippingFee(ZERO_MONEY)
                    .discountAmount(ZERO_MONEY)
                    .shippingRecipientName(address.recipientName())
                    .shippingRecipientPhone(address.recipientPhone())
                    .shippingAddressText(address.fullAddress())
                    .reservationKey(reservationKey)
                    .createdAt(now)
                    .updatedAt(now)
                    .build();

            BigDecimal grandSubtotal = ZERO_MONEY;
            for (Map.Entry<String, List<ReservedSkuSnapshot>> entry : byShop.entrySet()) {
                List<ReservedSkuSnapshot> shopItems = entry.getValue();
                String shopId = entry.getKey();
                String shopName = shopItems.get(0).shopName();

                ShopOrder shopOrder = ShopOrder.builder()
                        .id(UUID.randomUUID().toString())
                        .order(order)
                        .shopId(shopId)
                        .shopName(shopName)
                        .status(ShopOrderStatus.PENDING_PAYMENT)
                        .subtotalAmount(ZERO_MONEY)
                        .createdAt(now)
                        .updatedAt(now)
                        .build();

                BigDecimal shopSubtotal = ZERO_MONEY;
                for (ReservedSkuSnapshot sku : shopItems) {
                    BigDecimal unitPrice = sku.unitPrice().setScale(2, RoundingMode.HALF_UP);
                    int qty = sku.quantity();
                    BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(qty))
                            .setScale(2, RoundingMode.HALF_UP);
                    CartSelectedItem cartRef = cartBySku.get(sku.skuId());

                    OrderItem orderItem = OrderItem.builder()
                            .id(UUID.randomUUID().toString())
                            .shopOrder(shopOrder)
                            .skuId(sku.skuId())
                            .skuCode(sku.skuCode())
                            .productName(sku.productName())
                            .variantDescription(sku.variantDescription())
                            .unitPrice(unitPrice)
                            .quantity(qty)
                            .lineTotal(lineTotal)
                            .discountAmount(ZERO_MONEY)
                            .cartItemId(cartRef == null ? null : cartRef.cartItemId())
                            .cartItemVersion(cartRef == null ? null : cartRef.version())
                            .build();
                    shopOrder.getItems().add(orderItem);
                    shopSubtotal = shopSubtotal.add(lineTotal);
                }
                shopOrder.setSubtotalAmount(shopSubtotal.setScale(2, RoundingMode.HALF_UP));
                order.getShopOrders().add(shopOrder);
                grandSubtotal = grandSubtotal.add(shopSubtotal);
            }

            BigDecimal totalAmount = grandSubtotal
                    .add(order.getShippingFee())
                    .subtract(order.getDiscountAmount())
                    .setScale(2, RoundingMode.HALF_UP);
            order.setTotalAmount(totalAmount);

            orderRepository.save(order);

            checkoutRequestRepository.findById(checkoutId).ifPresent(cr -> {
                cr.setOrderId(order.getId());
                cr.setUpdatedAt(now);
                checkoutRequestRepository.save(cr);
            });

            return order;
        });
    }

    private OrderResponse completeCheckoutAndOrder(
            String checkoutId,
            String orderId,
            String paymentId,
            String paymentUrl
    ) {
        return txTemplate.execute(status -> {
            LocalDateTime now = nowVn();
            Order order = orderRepository.findByIdAndDeletedAtIsNull(orderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                            "Không tìm thấy đơn hàng."));
            order.setPaymentId(paymentId);
            order.setPaymentUrl(paymentUrl);
            order.setUpdatedAt(now);
            orderRepository.save(order);

            checkoutRequestRepository.findById(checkoutId).ifPresent(cr -> {
                cr.setStatus(CheckoutStatus.COMPLETED);
                cr.setOrderId(orderId);
                cr.setUpdatedAt(now);
                checkoutRequestRepository.save(cr);
            });
            return orderMapper.toOrderResponse(order);
        });
    }

    private void markCheckoutAndOrderFailed(String checkoutId, String orderId) {
        txTemplate.executeWithoutResult(status -> {
            LocalDateTime now = nowVn();
            orderRepository.findByIdAndDeletedAtIsNull(orderId).ifPresent(order -> {
                order.setStatus(OrderStatus.CANCELLED);
                order.setUpdatedAt(now);
                for (ShopOrder shopOrder : order.getShopOrders()) {
                    shopOrder.setStatus(ShopOrderStatus.CANCELLED);
                    shopOrder.setUpdatedAt(now);
                }
                orderRepository.save(order);
            });
            checkoutRequestRepository.findById(checkoutId).ifPresent(cr -> {
                cr.setStatus(CheckoutStatus.FAILED);
                cr.setUpdatedAt(now);
                checkoutRequestRepository.save(cr);
            });
        });
    }

    private void markCheckoutFailed(String checkoutId) {
        txTemplate.executeWithoutResult(status ->
                checkoutRequestRepository.findById(checkoutId).ifPresent(cr -> {
                    cr.setStatus(CheckoutStatus.FAILED);
                    cr.setUpdatedAt(nowVn());
                    checkoutRequestRepository.save(cr);
                })
        );
    }

    private void safeReleaseInventory(String reservationKey) {
        try {
            downstreamClient.releaseInventory(reservationKey);
        } catch (Exception ex) {
            LOG.warn("Compensation releaseInventory failed for reservationKey={}", reservationKey, ex);
        }
    }

    private void emitOrderPlacedEvents(
            String userId,
            OrderResponse orderResponse,
            List<CartSelectedItem> selectedItems
    ) {
        List<PurchasedItem> purchasedItems = selectedItems.stream()
                .map(item -> new PurchasedItem(
                        item.cartItemId(),
                        item.skuId(),
                        item.quantity(),
                        item.version()
                ))
                .toList();
        downstreamClient.emitOrderPlacedToCart(new OrderPlacedEvent(
                orderResponse.id(),
                userId,
                purchasedItems
        ));
        emitNotificationBestEffort(
                "OrderPlaced",
                userId,
                orderResponse.id(),
                null,
                orderResponse.status(),
                "Đặt hàng thành công",
                "Đơn hàng " + orderResponse.id() + " đã được tạo, vui lòng hoàn tất thanh toán.",
                Map.of(
                        "orderId", orderResponse.id(),
                        "totalAmount", orderResponse.totalAmount().toPlainString()
                )
        );
        emitAuditBestEffort(
                "OrderPlaced",
                userId,
                "CUSTOMER",
                "CREATE_ORDER",
                "ORDER",
                orderResponse.id(),
                "SUCCESS",
                Map.of(
                        "orderId", orderResponse.id(),
                        "totalAmount", orderResponse.totalAmount().toPlainString(),
                        "shopOrderCount", orderResponse.shopOrders().size()
                )
        );
    }

    private void emitNotificationBestEffort(
            String eventType,
            String userId,
            String orderId,
            String shopOrderId,
            String status,
            String title,
            String message,
            Map<String, Object> metadata
    ) {
        downstreamClient.emitNotification(new NotificationEventPayload(
                eventType,
                userId,
                orderId,
                shopOrderId,
                status,
                title,
                message,
                metadata
        ));
    }

    private void emitAuditBestEffort(
            String eventType,
            String actorId,
            String actorRole,
            String action,
            String targetType,
            String targetId,
            String result,
            Map<String, Object> metadata
    ) {
        downstreamClient.emitAudit(new AuditEventPayload(
                eventType,
                actorId,
                actorRole,
                action,
                targetType,
                targetId,
                result,
                MDC.get(CorrelationIdFilter.MDC_KEY),
                "order-service",
                metadata,
                nowVn()
        ));
    }

    private String resolveIdempotencyKey(String bodyKey, String headerKey) {
        if (bodyKey != null && !bodyKey.isBlank()) {
            return bodyKey.trim();
        }
        if (headerKey != null && !headerKey.isBlank()) {
            return headerKey.trim();
        }
        return UUID.randomUUID().toString();
    }

    private String resolveProviderCode(String paymentMethod) {
        if (paymentMethod == null || paymentMethod.isBlank()) {
            return "VNPAY";
        }
        return paymentMethod.trim().toUpperCase(Locale.ROOT);
    }

    private void validateSelectedCartItems(List<String> requestedIds, List<CartSelectedItem> selectedItems) {
        if (selectedItems == null || selectedItems.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                    "Không tìm thấy sản phẩm hợp lệ trong giỏ hàng.");
        }
        Set<String> returnedIds = selectedItems.stream()
                .map(CartSelectedItem::cartItemId)
                .collect(Collectors.toSet());
        for (String reqId : requestedIds) {
            if (!returnedIds.contains(reqId)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                        "Một số sản phẩm trong giỏ hàng không tồn tại hoặc không hợp lệ: " + reqId);
            }
        }
        for (CartSelectedItem item : selectedItems) {
            if (item.quantity() == null || item.quantity() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                        "Số lượng sản phẩm trong giỏ hàng phải lớn hơn 0.");
            }
        }
    }

    private List<ReservationItemRequest> buildReservationItems(List<CartSelectedItem> selectedItems) {
        Map<String, Integer> qtyBySku = new LinkedHashMap<>();
        for (CartSelectedItem item : selectedItems) {
            qtyBySku.merge(item.skuId(), item.quantity(), Integer::sum);
        }
        return qtyBySku.entrySet().stream()
                .map(e -> new ReservationItemRequest(e.getKey(), e.getValue()))
                .toList();
    }

    private void ensureOrderCancellable(Order order) {
        OrderStatus currentStatus = order.getStatus();
        if (currentStatus != OrderStatus.PENDING_PAYMENT && currentStatus != OrderStatus.PAID) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Đơn hàng ở trạng thái " + currentStatus + " không thể hủy.");
        }
        boolean hasShippedOrDelivered = order.getShopOrders().stream()
                .anyMatch(so -> so.getStatus() == ShopOrderStatus.SHIPPED
                        || so.getStatus() == ShopOrderStatus.DELIVERED);
        if (hasShippedOrDelivered) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Không thể hủy đơn hàng khi đã có kiện hàng đang giao hoặc đã giao.");
        }
    }

    private ShopOrderStatus parseSellerTargetStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID", "Trạng thái không được để trống.");
        }
        ShopOrderStatus target;
        try {
            target = ShopOrderStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                    "Trạng thái đơn hàng không hợp lệ: " + rawStatus);
        }
        if (target != ShopOrderStatus.PACKING
                && target != ShopOrderStatus.SHIPPED
                && target != ShopOrderStatus.DELIVERED
                && target != ShopOrderStatus.CANCELLED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID",
                    "Người bán chỉ có thể cập nhật sang PACKING, SHIPPED, DELIVERED hoặc CANCELLED.");
        }
        return target;
    }

    private void updateParentOrderStatusFromChildren(Order parentOrder, LocalDateTime now) {
        List<ShopOrder> children = parentOrder.getShopOrders();
        boolean allTerminal = !children.isEmpty() && children.stream()
                .allMatch(so -> so.getStatus() == ShopOrderStatus.DELIVERED
                        || so.getStatus() == ShopOrderStatus.CANCELLED);
        boolean anyDelivered = children.stream()
                .anyMatch(so -> so.getStatus() == ShopOrderStatus.DELIVERED);
        boolean anyProcessing = children.stream()
                .anyMatch(so -> so.getStatus() == ShopOrderStatus.PACKING
                        || so.getStatus() == ShopOrderStatus.SHIPPED
                        || so.getStatus() == ShopOrderStatus.DELIVERED);

        if (allTerminal) {
            parentOrder.setStatus(anyDelivered ? OrderStatus.COMPLETED : OrderStatus.CANCELLED);
        } else if (anyProcessing) {
            parentOrder.setStatus(OrderStatus.PROCESSING);
        }
        parentOrder.setUpdatedAt(now);
    }

    private void validatePaymentResultMatch(Order order, PaymentResultEventRequest request) {
        if (order.getPaymentId() != null
                && request.paymentId() != null
                && !order.getPaymentId().equals(request.paymentId())) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "paymentId không khớp với đơn hàng.");
        }
        if (request.amount() != null
                && order.getTotalAmount() != null
                && request.amount().compareTo(order.getTotalAmount()) != 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT",
                    "Số tiền thanh toán không khớp với tổng giá trị đơn hàng.");
        }
    }

    private void cancelOrderDueToInventoryConflict(String orderId) {
        txTemplate.executeWithoutResult(status ->
                orderRepository.findByIdForUpdate(orderId).ifPresent(order -> {
                    if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
                        LocalDateTime now = nowVn();
                        order.setStatus(OrderStatus.CANCELLED);
                        order.setUpdatedAt(now);
                        for (ShopOrder shopOrder : order.getShopOrders()) {
                            shopOrder.setStatus(ShopOrderStatus.CANCELLED);
                            shopOrder.setUpdatedAt(now);
                        }
                        orderRepository.save(order);
                    }
                })
        );
    }

    private Boolean parsePaymentOutcome(String status, String eventType) {
        if ("SUCCEEDED".equalsIgnoreCase(status) || "PaymentSucceeded".equalsIgnoreCase(eventType)) {
            return Boolean.TRUE;
        }
        if ("FAILED".equalsIgnoreCase(status)
                || "EXPIRED".equalsIgnoreCase(status)
                || "PaymentFailed".equalsIgnoreCase(eventType)
                || "PaymentExpired".equalsIgnoreCase(eventType)) {
            return Boolean.FALSE;
        }
        return null;
    }

    private LocalDateTime nowVn() {
        return LocalDateTime.now(ZONE_VN);
    }
}
