package com.eeasyshopping.orderservice.controller;

import com.eeasyshopping.orderservice.common.ApiException;
import com.eeasyshopping.orderservice.dto.ShopOrderResponse;
import com.eeasyshopping.orderservice.dto.UpdateSellerOrderStatusRequest;
import com.eeasyshopping.orderservice.security.AuthenticatedUser;
import com.eeasyshopping.orderservice.service.OrderService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/seller/orders")
public class SellerOrderController {

    private final OrderService orderService;

    public SellerOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public ResponseEntity<List<ShopOrderResponse>> listSellerOrders(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader
    ) {
        return ResponseEntity.ok(orderService.listSellerOrders(authorizationHeader));
    }

    @PatchMapping("/{shopOrderId}/status")
    public ResponseEntity<ShopOrderResponse> updateSellerOrderStatus(
            @PathVariable String shopOrderId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            Authentication authentication,
            @Valid @RequestBody UpdateSellerOrderStatusRequest request
    ) {
        String sellerUserId = extractUserId(authentication);
        return ResponseEntity.ok(orderService.updateSellerOrderStatus(
                shopOrderId,
                request.status(),
                authorizationHeader,
                sellerUserId
        ));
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
