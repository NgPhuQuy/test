package com.eeasyshopping.shopservice.controller;

import com.eeasyshopping.shopservice.dto.AddCollectionProductRequest;
import com.eeasyshopping.shopservice.dto.CreateCollectionRequest;
import com.eeasyshopping.shopservice.dto.ShopCollectionResponse;
import com.eeasyshopping.shopservice.dto.UpdateCollectionRequest;
import com.eeasyshopping.shopservice.security.AuthenticatedUser;
import com.eeasyshopping.shopservice.security.SecurityUtils;
import com.eeasyshopping.shopservice.service.ShopCollectionService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ShopCollectionController {

    private final ShopCollectionService collectionService;

    public ShopCollectionController(ShopCollectionService collectionService) {
        this.collectionService = collectionService;
    }

    @PostMapping("/shops/{shopId}/collections")
    public ResponseEntity<ShopCollectionResponse> create(
            Authentication authentication,
            @PathVariable String shopId,
            @Valid @RequestBody CreateCollectionRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(collectionService.create(shopId, user.userId(), request));
    }

    @GetMapping("/shops/{shopId}/collections")
    public ResponseEntity<List<ShopCollectionResponse>> list(
            Authentication authentication,
            @PathVariable String shopId
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(collectionService.listShopCollections(shopId, user.userId()));
    }

    @PatchMapping("/collections/{collectionId}")
    public ResponseEntity<ShopCollectionResponse> update(
            Authentication authentication,
            @PathVariable String collectionId,
            @Valid @RequestBody UpdateCollectionRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(collectionService.update(collectionId, user.userId(), request));
    }

    @DeleteMapping("/collections/{collectionId}")
    public ResponseEntity<Void> delete(
            Authentication authentication,
            @PathVariable String collectionId
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        collectionService.delete(collectionId, user.userId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/collections/{collectionId}/products")
    public ResponseEntity<ShopCollectionResponse> addProduct(
            Authentication authentication,
            @PathVariable String collectionId,
            @Valid @RequestBody AddCollectionProductRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(collectionService.addProduct(collectionId, user.userId(), request));
    }

    @DeleteMapping("/collections/{collectionId}/products/{productId}")
    public ResponseEntity<Void> removeProduct(
            Authentication authentication,
            @PathVariable String collectionId,
            @PathVariable String productId
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        collectionService.removeProduct(collectionId, productId, user.userId());
        return ResponseEntity.noContent().build();
    }
}
