package com.eeasyshopping.orderservice.controller;

import com.eeasyshopping.orderservice.common.ApiException;
import com.eeasyshopping.orderservice.dto.CheckoutRequest;
import com.eeasyshopping.orderservice.dto.OrderResponse;
import com.eeasyshopping.orderservice.dto.PaymentResultEventRequest;
import com.eeasyshopping.orderservice.security.AuthenticatedUser;
import com.eeasyshopping.orderservice.service.OrderService;
import com.eeasyshopping.orderservice.service.OrderService.CheckoutResult;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/checkout")
    public ResponseEntity<OrderResponse> checkout(
            Authentication authentication,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            @Valid @RequestBody CheckoutRequest request
    ) {
        String userId = extractUserId(authentication);
        CheckoutResult result = orderService.checkout(userId, request, headerIdempotencyKey);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.response());
    }

    @GetMapping
    public ResponseEntity<List<OrderResponse>> listMyOrders(Authentication authentication) {
        String userId = extractUserId(authentication);
        return ResponseEntity.ok(orderService.listMyOrders(userId));
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<OrderResponse> getOrder(
            @PathVariable String orderId,
            Authentication authentication
    ) {
        String userId = extractUserId(authentication);
        boolean canReadAll = authentication.getAuthorities().stream()
                .anyMatch(a -> "ORDER_READ_ALL".equals(a.getAuthority()));
        return ResponseEntity.ok(orderService.getOrder(orderId, userId, canReadAll));
    }

    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<OrderResponse> cancelOrder(
            @PathVariable String orderId,
            Authentication authentication
    ) {
        String userId = extractUserId(authentication);
        return ResponseEntity.ok(orderService.cancelOrder(orderId, userId));
    }

    @PostMapping("/events/payment-result")
    public ResponseEntity<OrderResponse> handlePaymentResult(
            @Valid @RequestBody PaymentResultEventRequest request
    ) {
        return ResponseEntity.ok(orderService.handlePaymentResult(request));
    }

    private String extractUserId(Authentication authentication) {
        if (authentication == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Chưa xác thực.");
        }
        if (authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return user.userId();
        }
        return authentication.getName();
    }
}
