package com.eeasyshopping.cartservice.controller;

import com.eeasyshopping.cartservice.common.ApiException;
import com.eeasyshopping.cartservice.dto.AddCartItemRequest;
import com.eeasyshopping.cartservice.dto.CartResponse;
import com.eeasyshopping.cartservice.dto.OrderPlacedEventRequest;
import com.eeasyshopping.cartservice.dto.OrderPlacedResponse;
import com.eeasyshopping.cartservice.dto.SelectedItemsResponse;
import com.eeasyshopping.cartservice.dto.UpdateCartItemRequest;
import com.eeasyshopping.cartservice.security.AuthenticatedUser;
import com.eeasyshopping.cartservice.security.JwtAndServiceAuthFilter;
import com.eeasyshopping.cartservice.service.CartService;
import com.eeasyshopping.cartservice.service.OrderPlacedService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
@Validated
public class CartController {

    private final CartService cartService;
    private final OrderPlacedService orderPlacedService;

    public CartController(CartService cartService, OrderPlacedService orderPlacedService) {
        this.cartService = cartService;
        this.orderPlacedService = orderPlacedService;
    }

    @GetMapping
    public ResponseEntity<CartResponse> getCart(Authentication authentication) {
        String ownerId = extractUserId(authentication);
        return ResponseEntity.ok(cartService.getCart(ownerId));
    }

    @PostMapping("/items")
    public ResponseEntity<CartResponse> addItem(
            @Valid @RequestBody AddCartItemRequest request,
            Authentication authentication
    ) {
        String ownerId = extractUserId(authentication);
        return ResponseEntity.ok(cartService.addItem(ownerId, request));
    }

    @PatchMapping("/items/{itemId}")
    public ResponseEntity<CartResponse> updateItemQuantity(
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateCartItemRequest request,
            Authentication authentication
    ) {
        String ownerId = extractUserId(authentication);
        return ResponseEntity.ok(cartService.updateItemQuantity(ownerId, itemId, request));
    }

    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<Void> deleteItem(
            @PathVariable UUID itemId,
            Authentication authentication
    ) {
        String ownerId = extractUserId(authentication);
        cartService.deleteItem(ownerId, itemId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/items")
    public ResponseEntity<Void> clearCart(Authentication authentication) {
        String ownerId = extractUserId(authentication);
        cartService.clearCart(ownerId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/{userId}/selected-items")
    public ResponseEntity<SelectedItemsResponse> getSelectedItems(
            @PathVariable UUID userId,
            @RequestParam @NotEmpty(message = "Danh sách ids là bắt buộc.") List<UUID> ids,
            Authentication authentication
    ) {
        boolean isSystem = hasSystemAuthority(authentication);
        if (!isSystem) {
            String currentUserId = extractUserId(authentication);
            if (!userId.toString().equals(currentUserId)) {
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "FORBIDDEN",
                        "Bạn không có quyền truy cập giỏ hàng của người dùng khác."
                );
            }
        }
        return ResponseEntity.ok(cartService.getSelectedItems(userId, ids));
    }

    @PostMapping("/events/order-placed")
    public ResponseEntity<OrderPlacedResponse> handleOrderPlaced(
            @Valid @RequestBody OrderPlacedEventRequest request
    ) {
        return ResponseEntity.ok(orderPlacedService.processOrderPlaced(request));
    }

    private boolean hasSystemAuthority(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    private String extractUserId(Authentication authentication) {
        if (authentication == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Chưa xác thực.");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof AuthenticatedUser user) {
            return user.userId();
        }
        if (principal instanceof UserDetails userDetails) {
            return userDetails.getUsername();
        }
        return authentication.getName();
    }
}
