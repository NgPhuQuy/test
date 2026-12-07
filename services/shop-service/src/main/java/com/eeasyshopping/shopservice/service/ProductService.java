package com.eeasyshopping.shopservice.service;

import com.eeasyshopping.shopservice.common.ApiException;
import com.eeasyshopping.shopservice.common.GlobalExceptionHandler;
import com.eeasyshopping.shopservice.domain.Category;
import com.eeasyshopping.shopservice.domain.Inventory;
import com.eeasyshopping.shopservice.domain.Product;
import com.eeasyshopping.shopservice.domain.ProductCategory;
import com.eeasyshopping.shopservice.domain.ProductCategoryId;
import com.eeasyshopping.shopservice.domain.ProductImage;
import com.eeasyshopping.shopservice.domain.Shop;
import com.eeasyshopping.shopservice.domain.Sku;
import com.eeasyshopping.shopservice.dto.CreateProductRequest;
import com.eeasyshopping.shopservice.dto.CreateSkuRequest;
import com.eeasyshopping.shopservice.dto.InventoryResponse;
import com.eeasyshopping.shopservice.dto.ModerateProductRequest;
import com.eeasyshopping.shopservice.dto.ProductDetailResponse;
import com.eeasyshopping.shopservice.dto.ProductImageResponse;
import com.eeasyshopping.shopservice.dto.SkuResponse;
import com.eeasyshopping.shopservice.dto.UpdateInventoryRequest;
import com.eeasyshopping.shopservice.dto.UpdateProductRequest;
import com.eeasyshopping.shopservice.dto.UpdateSkuRequest;
import com.eeasyshopping.shopservice.repository.CategoryRepository;
import com.eeasyshopping.shopservice.repository.InventoryRepository;
import com.eeasyshopping.shopservice.repository.ProductCategoryRepository;
import com.eeasyshopping.shopservice.repository.ProductImageRepository;
import com.eeasyshopping.shopservice.repository.ProductRepository;
import com.eeasyshopping.shopservice.repository.ShopRepository;
import com.eeasyshopping.shopservice.repository.SkuRepository;
import com.eeasyshopping.shopservice.security.AuthenticatedUser;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_INACTIVE = "INACTIVE";
    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_MODERATED = "MODERATED";

    private static final Set<String> SELLER_PRODUCT_STATUSES = Set.of(STATUS_ACTIVE, STATUS_INACTIVE, STATUS_DRAFT);
    private static final Set<String> MODERATE_PRODUCT_STATUSES = Set.of(
            STATUS_ACTIVE, STATUS_INACTIVE, STATUS_MODERATED
    );
    private static final Set<String> SKU_STATUSES = Set.of(STATUS_ACTIVE, STATUS_INACTIVE);

    private final ProductRepository productRepository;
    private final ProductCategoryRepository productCategoryRepository;
    private final ProductImageRepository productImageRepository;
    private final SkuRepository skuRepository;
    private final InventoryRepository inventoryRepository;
    private final CategoryRepository categoryRepository;
    private final ShopRepository shopRepository;
    private final ShopService shopService;
    private final AuditEventPublisher auditEventPublisher;

    public ProductService(
            ProductRepository productRepository,
            ProductCategoryRepository productCategoryRepository,
            ProductImageRepository productImageRepository,
            SkuRepository skuRepository,
            InventoryRepository inventoryRepository,
            CategoryRepository categoryRepository,
            ShopRepository shopRepository,
            ShopService shopService,
            AuditEventPublisher auditEventPublisher
    ) {
        this.productRepository = productRepository;
        this.productCategoryRepository = productCategoryRepository;
        this.productImageRepository = productImageRepository;
        this.skuRepository = skuRepository;
        this.inventoryRepository = inventoryRepository;
        this.categoryRepository = categoryRepository;
        this.shopRepository = shopRepository;
        this.shopService = shopService;
        this.auditEventPublisher = auditEventPublisher;
    }

    @Transactional
    public ProductDetailResponse createProduct(String shopId, String ownerId, CreateProductRequest req) {
        Shop shop = shopService.requireOwnedShop(shopId, ownerId);
        String status = normalizeStatus(req.status(), STATUS_ACTIVE, SELLER_PRODUCT_STATUSES, "sản phẩm");
        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);

        Product product = new Product();
        product.setId(UUID.randomUUID().toString());
        product.setShopId(shop.getId());
        product.setName(req.name().trim());
        product.setDescription(req.description());
        product.setStatus(status);
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        productRepository.save(product);

        saveProductCategories(product.getId(), req.categoryIds());
        saveProductImages(product.getId(), req.imageUrls(), now);
        saveInlineSkus(product.getId(), req.skus(), now);

        return buildDetailResponse(product, shop.getName(), false);
    }

    @Transactional(readOnly = true)
    public Page<ProductDetailResponse> listShopProducts(String shopId, String ownerId, int page, int size) {
        Shop shop = shopService.requireOwnedShop(shopId, ownerId);
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        Page<Product> products = productRepository.findByShopIdAndDeletedAtIsNullOrderByCreatedAtDesc(
                shop.getId(), pageable
        );
        return hydratePage(products, pageable, false);
    }

    @Transactional
    public ProductDetailResponse updateProduct(String productId, String ownerId, UpdateProductRequest req) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm."));
        Shop shop = shopService.requireOwnedShop(product.getShopId(), ownerId);

        if (req.name() != null && !req.name().isBlank()) {
            product.setName(req.name().trim());
        }
        if (req.description() != null) {
            product.setDescription(req.description());
        }
        if (req.status() != null && !req.status().isBlank()) {
            String newStatus = normalizeStatus(req.status(), product.getStatus(), SELLER_PRODUCT_STATUSES, "sản phẩm");
            if (STATUS_MODERATED.equals(product.getStatus()) && STATUS_ACTIVE.equals(newStatus)) {
                throw ApiException.conflict("Sản phẩm đang bị kiểm duyệt, không thể tự kích hoạt lại.");
            }
            product.setStatus(newStatus);
        }

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        product.setUpdatedAt(now);
        productRepository.save(product);

        if (req.categoryIds() != null) {
            productCategoryRepository.deleteByIdProductId(productId);
            productCategoryRepository.flush();
            saveProductCategories(productId, req.categoryIds());
        }
        if (req.imageUrls() != null) {
            productImageRepository.deleteByProductId(productId);
            productImageRepository.flush();
            saveProductImages(productId, req.imageUrls(), now);
        }

        return buildDetailResponse(product, shop.getName(), false);
    }

    @Transactional
    public void deleteProduct(String productId, String ownerId) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm."));
        shopService.requireOwnedShop(product.getShopId(), ownerId);

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        product.setDeletedAt(now);
        product.setStatus(STATUS_INACTIVE);
        product.setUpdatedAt(now);
        productRepository.save(product);

        List<Sku> skus = skuRepository.findByProductIdAndDeletedAtIsNullOrderByCreatedAtAsc(productId);
        for (Sku sku : skus) {
            sku.setDeletedAt(now);
            sku.setStatus(STATUS_INACTIVE);
            sku.setUpdatedAt(now);
        }
        skuRepository.saveAll(skus);
    }

    @Transactional
    public ProductDetailResponse moderateProduct(
            String productId,
            ModerateProductRequest req,
            AuthenticatedUser actor
    ) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm."));
        String newStatus = normalizeStatus(req.status(), product.getStatus(), MODERATE_PRODUCT_STATUSES, "kiểm duyệt");
        String previousStatus = product.getStatus();

        product.setStatus(newStatus);
        product.setUpdatedAt(LocalDateTime.now(GlobalExceptionHandler.ZONE_VN));
        Product saved = productRepository.save(product);

        String shopName = shopRepository.findByIdAndDeletedAtIsNull(saved.getShopId())
                .map(Shop::getName)
                .orElse(null);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("previousStatus", previousStatus);
        metadata.put("newStatus", newStatus);
        if (req.reason() != null && !req.reason().isBlank()) {
            metadata.put("reason", req.reason().trim());
        }
        auditEventPublisher.publish(
                "ProductModerated",
                actor.userId(),
                firstRole(actor, "ADMIN"),
                "MODERATE_PRODUCT",
                "PRODUCT",
                saved.getId(),
                "SUCCESS",
                metadata
        );

        return buildDetailResponse(saved, shopName, false);
    }

    @Transactional
    public SkuResponse createSku(String productId, String ownerId, CreateSkuRequest req) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm."));
        shopService.requireOwnedShop(product.getShopId(), ownerId);

        String skuCode = req.skuCode().trim();
        if (skuRepository.existsBySkuCode(skuCode)) {
            throw ApiException.conflict("Mã SKU đã tồn tại: " + skuCode);
        }
        String status = normalizeStatus(req.status(), STATUS_ACTIVE, SKU_STATUSES, "SKU");
        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);

        Sku sku = new Sku();
        sku.setId(UUID.randomUUID().toString());
        sku.setProductId(productId);
        sku.setSkuCode(skuCode);
        sku.setVariantDescription(req.variantDescription());
        sku.setPrice(req.price());
        sku.setStatus(status);
        sku.setCreatedAt(now);
        sku.setUpdatedAt(now);
        skuRepository.save(sku);

        int initialStock = req.initialStock() != null ? req.initialStock() : 0;
        Inventory inventory = new Inventory();
        inventory.setSkuId(sku.getId());
        inventory.setStockQuantity(initialStock);
        inventory.setReservedQuantity(0);
        inventory.setUpdatedAt(now);
        inventoryRepository.save(inventory);

        return toSkuResponse(sku, inventory);
    }

    @Transactional
    public SkuResponse updateSku(String skuId, String ownerId, UpdateSkuRequest req) {
        Sku sku = skuRepository.findByIdAndDeletedAtIsNull(skuId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy SKU."));
        Product product = productRepository.findByIdAndDeletedAtIsNull(sku.getProductId())
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm."));
        shopService.requireOwnedShop(product.getShopId(), ownerId);

        if (req.skuCode() != null && !req.skuCode().isBlank()) {
            String newCode = req.skuCode().trim();
            if (skuRepository.existsBySkuCodeAndIdNot(newCode, skuId)) {
                throw ApiException.conflict("Mã SKU đã tồn tại: " + newCode);
            }
            sku.setSkuCode(newCode);
        }
        if (req.variantDescription() != null) {
            sku.setVariantDescription(req.variantDescription());
        }
        if (req.price() != null) {
            sku.setPrice(req.price());
        }
        if (req.status() != null && !req.status().isBlank()) {
            sku.setStatus(normalizeStatus(req.status(), sku.getStatus(), SKU_STATUSES, "SKU"));
        }
        sku.setUpdatedAt(LocalDateTime.now(GlobalExceptionHandler.ZONE_VN));
        Sku saved = skuRepository.save(sku);

        Inventory inventory = inventoryRepository.findById(skuId).orElse(null);
        return toSkuResponse(saved, inventory);
    }

    @Transactional
    public void deleteSku(String skuId, String ownerId) {
        Sku sku = skuRepository.findByIdAndDeletedAtIsNull(skuId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy SKU."));
        Product product = productRepository.findByIdAndDeletedAtIsNull(sku.getProductId())
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm."));
        shopService.requireOwnedShop(product.getShopId(), ownerId);

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        sku.setDeletedAt(now);
        sku.setStatus(STATUS_INACTIVE);
        sku.setUpdatedAt(now);
        skuRepository.save(sku);
    }

    @Transactional
    public InventoryResponse updateInventory(String skuId, String ownerId, UpdateInventoryRequest req) {
        Sku sku = skuRepository.findByIdAndDeletedAtIsNull(skuId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy SKU."));
        Product product = productRepository.findByIdAndDeletedAtIsNull(sku.getProductId())
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm."));
        shopService.requireOwnedShop(product.getShopId(), ownerId);

        Inventory inventory = inventoryRepository.findBySkuIdForUpdate(skuId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy bản ghi tồn kho cho SKU."));

        int newStock = req.stockQuantity();
        if (newStock < inventory.getReservedQuantity()) {
            throw ApiException.conflict("Số lượng tồn kho mới không được nhỏ hơn số lượng đang giữ.");
        }

        inventory.setStockQuantity(newStock);
        inventory.setUpdatedAt(LocalDateTime.now(GlobalExceptionHandler.ZONE_VN));
        Inventory saved = inventoryRepository.save(inventory);
        return new InventoryResponse(
                saved.getSkuId(),
                saved.getStockQuantity(),
                saved.getReservedQuantity(),
                Math.max(0, saved.getStockQuantity() - saved.getReservedQuantity()),
                saved.getUpdatedAt()
        );
    }

    @Transactional(readOnly = true)
    public Page<ProductDetailResponse> searchPublicProducts(
            String q,
            String categoryId,
            String shopId,
            int page,
            int size
    ) {
        String normalizedQ = (q == null || q.isBlank()) ? null : q.trim();
        String normalizedCategoryId = (categoryId == null || categoryId.isBlank()) ? null : categoryId.trim();
        String normalizedShopId = (shopId == null || shopId.isBlank()) ? null : shopId.trim();
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        Page<Product> products = productRepository.searchPublicProducts(
                normalizedQ, normalizedCategoryId, normalizedShopId, pageable
        );
        return hydratePage(products, pageable, true);
    }

    @Transactional(readOnly = true)
    public ProductDetailResponse getPublicProduct(String productId) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm."));
        if (!STATUS_ACTIVE.equals(product.getStatus())) {
            throw ApiException.notFound("Không tìm thấy sản phẩm.");
        }
        Shop shop = shopRepository.findByIdAndStatusAndDeletedAtIsNull(product.getShopId(), ShopService.STATUS_ACTIVE)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm."));
        return buildDetailResponse(product, shop.getName(), true);
    }

    private void saveProductCategories(String productId, List<String> categoryIds) {
        if (categoryIds == null || categoryIds.isEmpty()) {
            return;
        }
        List<String> distinctIds = categoryIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (distinctIds.isEmpty()) {
            return;
        }
        List<Category> found = categoryRepository.findByIdInAndDeletedAtIsNull(distinctIds);
        if (found.size() != distinctIds.size()) {
            throw ApiException.badRequest("Một hoặc nhiều categoryId không tồn tại.");
        }
        List<ProductCategory> links = new ArrayList<>();
        for (String categoryId : distinctIds) {
            links.add(new ProductCategory(new ProductCategoryId(productId, categoryId)));
        }
        productCategoryRepository.saveAll(links);
    }

    private void saveProductImages(String productId, List<String> imageUrls, LocalDateTime now) {
        if (imageUrls == null || imageUrls.isEmpty()) {
            return;
        }
        List<ProductImage> images = new ArrayList<>();
        int index = 0;
        for (String url : imageUrls) {
            if (url == null || url.isBlank()) {
                continue;
            }
            ProductImage image = new ProductImage();
            image.setId(UUID.randomUUID().toString());
            image.setProductId(productId);
            image.setUrl(url.trim());
            image.setSortOrder(index++);
            image.setCreatedAt(now);
            images.add(image);
        }
        if (!images.isEmpty()) {
            productImageRepository.saveAll(images);
        }
    }

    private void saveInlineSkus(String productId, List<CreateSkuRequest> skus, LocalDateTime now) {
        if (skus == null || skus.isEmpty()) {
            return;
        }
        Set<String> seenCodes = new HashSet<>();
        List<Sku> skuEntities = new ArrayList<>();
        List<Inventory> invEntities = new ArrayList<>();

        for (CreateSkuRequest req : skus) {
            String code = req.skuCode().trim();
            if (!seenCodes.add(code) || skuRepository.existsBySkuCode(code)) {
                throw ApiException.conflict("Mã SKU đã tồn tại: " + code);
            }
            String skuStatus = normalizeStatus(req.status(), STATUS_ACTIVE, SKU_STATUSES, "SKU");
            Sku sku = new Sku();
            sku.setId(UUID.randomUUID().toString());
            sku.setProductId(productId);
            sku.setSkuCode(code);
            sku.setVariantDescription(req.variantDescription());
            sku.setPrice(req.price());
            sku.setStatus(skuStatus);
            sku.setCreatedAt(now);
            sku.setUpdatedAt(now);
            skuEntities.add(sku);

            Inventory inv = new Inventory();
            inv.setSkuId(sku.getId());
            inv.setStockQuantity(req.initialStock() != null ? req.initialStock() : 0);
            inv.setReservedQuantity(0);
            inv.setUpdatedAt(now);
            invEntities.add(inv);
        }
        skuRepository.saveAll(skuEntities);
        inventoryRepository.saveAll(invEntities);
    }

    private Page<ProductDetailResponse> hydratePage(Page<Product> page, Pageable pageable, boolean activeSkusOnly) {
        List<Product> products = page.getContent();
        if (products.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, page.getTotalElements());
        }
        List<String> productIds = products.stream().map(Product::getId).toList();
        Set<String> shopIds = new HashSet<>();
        for (Product product : products) {
            shopIds.add(product.getShopId());
        }

        Map<String, String> shopNameMap = new HashMap<>();
        for (Shop shop : shopRepository.findByIdInAndDeletedAtIsNull(shopIds)) {
            shopNameMap.put(shop.getId(), shop.getName());
        }

        Map<String, List<String>> categoriesByProduct = new HashMap<>();
        for (ProductCategory pc : productCategoryRepository.findByIdProductIdIn(productIds)) {
            categoriesByProduct.computeIfAbsent(pc.getId().getProductId(), k -> new ArrayList<>())
                    .add(pc.getId().getCategoryId());
        }

        Map<String, List<ProductImageResponse>> imagesByProduct = new HashMap<>();
        for (ProductImage img : productImageRepository.findByProductIdInOrderBySortOrderAsc(productIds)) {
            imagesByProduct.computeIfAbsent(img.getProductId(), k -> new ArrayList<>())
                    .add(new ProductImageResponse(img.getId(), img.getUrl(), img.getSortOrder()));
        }

        List<Sku> allSkus = skuRepository.findByProductIdInAndDeletedAtIsNullOrderByCreatedAtAsc(productIds);
        List<String> skuIds = allSkus.stream().map(Sku::getId).toList();
        Map<String, Inventory> invBySku = new HashMap<>();
        if (!skuIds.isEmpty()) {
            for (Inventory inv : inventoryRepository.findBySkuIdIn(skuIds)) {
                invBySku.put(inv.getSkuId(), inv);
            }
        }

        Map<String, List<SkuResponse>> skusByProduct = new HashMap<>();
        for (Sku sku : allSkus) {
            if (activeSkusOnly && !STATUS_ACTIVE.equals(sku.getStatus())) {
                continue;
            }
            skusByProduct.computeIfAbsent(sku.getProductId(), k -> new ArrayList<>())
                    .add(toSkuResponse(sku, invBySku.get(sku.getId())));
        }

        List<ProductDetailResponse> responses = new ArrayList<>(products.size());
        for (Product p : products) {
            responses.add(new ProductDetailResponse(
                    p.getId(),
                    p.getShopId(),
                    shopNameMap.get(p.getShopId()),
                    p.getName(),
                    p.getDescription(),
                    p.getStatus(),
                    categoriesByProduct.getOrDefault(p.getId(), List.of()),
                    imagesByProduct.getOrDefault(p.getId(), List.of()),
                    skusByProduct.getOrDefault(p.getId(), List.of()),
                    p.getCreatedAt(),
                    p.getUpdatedAt()
            ));
        }
        return new PageImpl<>(responses, pageable, page.getTotalElements());
    }

    private ProductDetailResponse buildDetailResponse(Product product, String shopName, boolean activeSkusOnly) {
        List<String> categoryIds = productCategoryRepository.findByIdProductId(product.getId()).stream()
                .map(pc -> pc.getId().getCategoryId())
                .toList();
        List<ProductImageResponse> images = productImageRepository
                .findByProductIdOrderBySortOrderAsc(product.getId()).stream()
                .map(img -> new ProductImageResponse(img.getId(), img.getUrl(), img.getSortOrder()))
                .toList();

        List<Sku> skus = skuRepository.findByProductIdAndDeletedAtIsNullOrderByCreatedAtAsc(product.getId());
        List<String> skuIds = skus.stream().map(Sku::getId).toList();
        Map<String, Inventory> invMap = new HashMap<>();
        if (!skuIds.isEmpty()) {
            for (Inventory inv : inventoryRepository.findBySkuIdIn(skuIds)) {
                invMap.put(inv.getSkuId(), inv);
            }
        }
        List<SkuResponse> skuResponses = new ArrayList<>();
        for (Sku sku : skus) {
            if (activeSkusOnly && !STATUS_ACTIVE.equals(sku.getStatus())) {
                continue;
            }
            skuResponses.add(toSkuResponse(sku, invMap.get(sku.getId())));
        }
        return new ProductDetailResponse(
                product.getId(),
                product.getShopId(),
                shopName,
                product.getName(),
                product.getDescription(),
                product.getStatus(),
                categoryIds,
                images,
                skuResponses,
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }

    private SkuResponse toSkuResponse(Sku sku, Inventory inventory) {
        int stock = inventory != null ? inventory.getStockQuantity() : 0;
        int reserved = inventory != null ? inventory.getReservedQuantity() : 0;
        int available = Math.max(0, stock - reserved);
        return new SkuResponse(
                sku.getId(),
                sku.getProductId(),
                sku.getSkuCode(),
                sku.getVariantDescription(),
                sku.getPrice(),
                sku.getStatus(),
                stock,
                reserved,
                available,
                sku.getCreatedAt(),
                sku.getUpdatedAt()
        );
    }

    private String normalizeStatus(String raw, String fallback, Set<String> allowed, String label) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String normalized = raw.trim().toUpperCase();
        if (!allowed.contains(normalized)) {
            throw ApiException.badRequest("Trạng thái " + label + " không hợp lệ.");
        }
        return normalized;
    }

    private String firstRole(AuthenticatedUser user, String fallback) {
        if (user.roles() == null || user.roles().isEmpty()) {
            return fallback;
        }
        return user.roles().get(0);
    }
}
