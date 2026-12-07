package com.eeasyshopping.shopservice.controller;

import com.eeasyshopping.shopservice.dto.CreateProductRequest;
import com.eeasyshopping.shopservice.dto.CreateSkuRequest;
import com.eeasyshopping.shopservice.dto.InventoryResponse;
import com.eeasyshopping.shopservice.dto.ModerateProductRequest;
import com.eeasyshopping.shopservice.dto.ProductDetailResponse;
import com.eeasyshopping.shopservice.dto.SkuResponse;
import com.eeasyshopping.shopservice.dto.UpdateInventoryRequest;
import com.eeasyshopping.shopservice.dto.UpdateProductRequest;
import com.eeasyshopping.shopservice.dto.UpdateSkuRequest;
import com.eeasyshopping.shopservice.security.AuthenticatedUser;
import com.eeasyshopping.shopservice.security.SecurityUtils;
import com.eeasyshopping.shopservice.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping("/shops/{shopId}/products")
    public ResponseEntity<ProductDetailResponse> createProduct(
            Authentication authentication,
            @PathVariable String shopId,
            @Valid @RequestBody CreateProductRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.createProduct(shopId, user.userId(), request));
    }

    @GetMapping("/shops/{shopId}/products")
    public ResponseEntity<Page<ProductDetailResponse>> listShopProducts(
            Authentication authentication,
            @PathVariable String shopId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(productService.listShopProducts(shopId, user.userId(), page, size));
    }

    @PatchMapping("/products/{productId}")
    public ResponseEntity<ProductDetailResponse> updateProduct(
            Authentication authentication,
            @PathVariable String productId,
            @Valid @RequestBody UpdateProductRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(productService.updateProduct(productId, user.userId(), request));
    }

    @DeleteMapping("/products/{productId}")
    public ResponseEntity<Void> deleteProduct(
            Authentication authentication,
            @PathVariable String productId
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        productService.deleteProduct(productId, user.userId());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/products/{productId}/moderate")
    public ResponseEntity<ProductDetailResponse> moderateProduct(
            Authentication authentication,
            @PathVariable String productId,
            @Valid @RequestBody ModerateProductRequest request
    ) {
        AuthenticatedUser actor = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(productService.moderateProduct(productId, request, actor));
    }

    @PostMapping("/products/{productId}/skus")
    public ResponseEntity<SkuResponse> createSku(
            Authentication authentication,
            @PathVariable String productId,
            @Valid @RequestBody CreateSkuRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.createSku(productId, user.userId(), request));
    }

    @PatchMapping("/skus/{skuId}")
    public ResponseEntity<SkuResponse> updateSku(
            Authentication authentication,
            @PathVariable String skuId,
            @Valid @RequestBody UpdateSkuRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(productService.updateSku(skuId, user.userId(), request));
    }

    @DeleteMapping("/skus/{skuId}")
    public ResponseEntity<Void> deleteSku(
            Authentication authentication,
            @PathVariable String skuId
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        productService.deleteSku(skuId, user.userId());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/skus/{skuId}/inventory")
    public ResponseEntity<InventoryResponse> updateInventory(
            Authentication authentication,
            @PathVariable String skuId,
            @Valid @RequestBody UpdateInventoryRequest request
    ) {
        AuthenticatedUser user = SecurityUtils.requireUser(authentication);
        return ResponseEntity.ok(productService.updateInventory(skuId, user.userId(), request));
    }
}
