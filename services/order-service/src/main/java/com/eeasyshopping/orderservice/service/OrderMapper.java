package com.eeasyshopping.orderservice.service;

import com.eeasyshopping.orderservice.domain.Order;
import com.eeasyshopping.orderservice.domain.OrderItem;
import com.eeasyshopping.orderservice.domain.ShopOrder;
import com.eeasyshopping.orderservice.dto.OrderItemResponse;
import com.eeasyshopping.orderservice.dto.OrderResponse;
import com.eeasyshopping.orderservice.dto.ShopOrderResponse;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class OrderMapper {

    public OrderResponse toOrderResponse(Order order) {
        List<ShopOrderResponse> shopOrderResponses = order.getShopOrders().stream()
                .map(so -> toShopOrderResponse(so, order))
                .toList();
        return new OrderResponse(
                order.getId(),
                order.getUserId(),
                order.getStatus().name(),
                order.getTotalAmount(),
                order.getShippingFee(),
                order.getDiscountAmount(),
                order.getShippingRecipientName(),
                order.getShippingRecipientPhone(),
                order.getShippingAddressText(),
                order.getReservationKey(),
                order.getPaymentId(),
                order.getPaymentUrl(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                shopOrderResponses
        );
    }

    public ShopOrderResponse toShopOrderResponse(ShopOrder shopOrder) {
        return toShopOrderResponse(shopOrder, shopOrder.getOrder());
    }

    private ShopOrderResponse toShopOrderResponse(ShopOrder shopOrder, Order order) {
        List<OrderItemResponse> itemResponses = shopOrder.getItems().stream()
                .map(this::toOrderItemResponse)
                .toList();
        return new ShopOrderResponse(
                shopOrder.getId(),
                order.getId(),
                shopOrder.getShopId(),
                shopOrder.getShopName(),
                shopOrder.getStatus().name(),
                shopOrder.getSubtotalAmount(),
                order.getShippingRecipientName(),
                order.getShippingRecipientPhone(),
                order.getShippingAddressText(),
                shopOrder.getCreatedAt(),
                shopOrder.getUpdatedAt(),
                itemResponses
        );
    }

    private OrderItemResponse toOrderItemResponse(OrderItem item) {
        return new OrderItemResponse(
                item.getId(),
                item.getSkuId(),
                item.getSkuCode(),
                item.getProductName(),
                item.getVariantDescription(),
                item.getUnitPrice(),
                item.getQuantity(),
                item.getLineTotal(),
                item.getDiscountAmount(),
                item.getCartItemId(),
                item.getCartItemVersion()
        );
    }
}
