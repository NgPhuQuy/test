package com.eeasyshopping.shopservice.controller;

import com.eeasyshopping.shopservice.dto.CreateShopRequest;
import com.eeasyshopping.shopservice.dto.ShopResponse;
import com.eeasyshopping.shopservice.dto.UpdateShopRequest;
import com.eeasyshopping.shopservice.dto.UpdateShopStatusRequest;
import com.eeasyshopping.shopservice.security.AuthenticatedUser;
import com.eeasyshopping.shopservice.security.SecurityUtils;
import com.eeasyshopping.shopservice.service.ShopService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops")
public class ShopController {

    private final ShopService shopService;

    public ShopController(ShopService shopService) {
        this.shopService = shopService;
    }

    @PostMapping
    public ResponseEntity<ShopResponse> createShop(
            Authentication authentication,
            @Valid @RequestBody CreateShopRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireVerifiedUser(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(shopService.createShop(user, request));
    }

    @GetMapping("/me")
    public ResponseEntity<ShopResponse> getMyShop(Authentication authentication) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(shopService.getMyShop(user.userId()));
    }

    @PatchMapping("/{shopId}")
    public ResponseEntity<ShopResponse> updateShop(
            Authentication authentication,
            @PathVariable String shopId,
            @Valid @RequestBody UpdateShopRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(shopService.updateShop(shopId, user.userId(), request));
    }

    @PatchMapping("/{shopId}/status")
    public ResponseEntity<ShopResponse> updateShopStatus(
            Authentication authentication,
            @PathVariable String shopId,
            @Valid @RequestBody UpdateShopStatusRequest request
    ) {
        AuthenticatedUser actor = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(shopService.updateShopStatus(shopId, request, actor));
    }
}
