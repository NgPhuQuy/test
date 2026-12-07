package com.eeasyshopping.shopservice.controller;

import com.eeasyshopping.shopservice.dto.CategoryResponse;
import com.eeasyshopping.shopservice.dto.ProductDetailResponse;
import com.eeasyshopping.shopservice.dto.ShopCollectionResponse;
import com.eeasyshopping.shopservice.dto.ShopResponse;
import com.eeasyshopping.shopservice.service.CategoryService;
import com.eeasyshopping.shopservice.service.ProductService;
import com.eeasyshopping.shopservice.service.ShopCollectionService;
import com.eeasyshopping.shopservice.service.ShopService;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public")
public class PublicCatalogController {

    private final CategoryService categoryService;
    private final ProductService productService;
    private final ShopService shopService;
    private final ShopCollectionService shopCollectionService;

    public PublicCatalogController(
            CategoryService categoryService,
            ProductService productService,
            ShopService shopService,
            ShopCollectionService shopCollectionService
    ) {
        this.categoryService = categoryService;
        this.productService = productService;
        this.shopService = shopService;
        this.shopCollectionService = shopCollectionService;
    }

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryResponse>> listCategories() {
        return ResponseEntity.ok(categoryService.listPublicCategories());
    }

    @GetMapping("/products")
    public ResponseEntity<Page<ProductDetailResponse>> searchProducts(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String shopId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(productService.searchPublicProducts(q, categoryId, shopId, page, size));
    }

    @GetMapping("/products/{productId}")
    public ResponseEntity<ProductDetailResponse> getProduct(@PathVariable String productId) {
        return ResponseEntity.ok(productService.getPublicProduct(productId));
    }

    @GetMapping("/shops/{shopId}")
    public ResponseEntity<ShopResponse> getShop(@PathVariable String shopId) {
        return ResponseEntity.ok(shopService.getPublicShop(shopId));
    }

    @GetMapping("/shops/{shopId}/collections")
    public ResponseEntity<List<ShopCollectionResponse>> getShopCollections(@PathVariable String shopId) {
        return ResponseEntity.ok(shopCollectionService.listPublicCollections(shopId));
    }
}
