package com.eeasyshopping.shopservice.service;

import com.eeasyshopping.shopservice.common.ApiException;
import com.eeasyshopping.shopservice.common.GlobalExceptionHandler;
import com.eeasyshopping.shopservice.domain.Product;
import com.eeasyshopping.shopservice.domain.Shop;
import com.eeasyshopping.shopservice.domain.ShopCollection;
import com.eeasyshopping.shopservice.domain.ShopCollectionItem;
import com.eeasyshopping.shopservice.domain.ShopCollectionItemId;
import com.eeasyshopping.shopservice.dto.AddCollectionProductRequest;
import com.eeasyshopping.shopservice.dto.CollectionItemResponse;
import com.eeasyshopping.shopservice.dto.CreateCollectionRequest;
import com.eeasyshopping.shopservice.dto.ShopCollectionResponse;
import com.eeasyshopping.shopservice.dto.UpdateCollectionRequest;
import com.eeasyshopping.shopservice.repository.ProductRepository;
import com.eeasyshopping.shopservice.repository.ShopCollectionItemRepository;
import com.eeasyshopping.shopservice.repository.ShopCollectionRepository;
import com.eeasyshopping.shopservice.repository.ShopRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopCollectionService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_INACTIVE = "INACTIVE";
    private static final Set<String> VALID_STATUSES = Set.of(STATUS_ACTIVE, STATUS_INACTIVE);

    private final ShopCollectionRepository collectionRepository;
    private final ShopCollectionItemRepository itemRepository;
    private final ProductRepository productRepository;
    private final ShopRepository shopRepository;
    private final ShopService shopService;

    public ShopCollectionService(
            ShopCollectionRepository collectionRepository,
            ShopCollectionItemRepository itemRepository,
            ProductRepository productRepository,
            ShopRepository shopRepository,
            ShopService shopService
    ) {
        this.collectionRepository = collectionRepository;
        this.itemRepository = itemRepository;
        this.productRepository = productRepository;
        this.shopRepository = shopRepository;
        this.shopService = shopService;
    }

    @Transactional
    public ShopCollectionResponse create(String shopId, String ownerId, CreateCollectionRequest req) {
        Shop shop = shopService.requireOwnedShop(shopId, ownerId);
        String status = normalizeStatus(req.status(), STATUS_ACTIVE);
        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);

        ShopCollection collection = new ShopCollection();
        collection.setId(UUID.randomUUID().toString());
        collection.setShopId(shop.getId());
        collection.setName(req.name().trim());
        collection.setDescription(req.description());
        collection.setStatus(status);
        collection.setCreatedAt(now);
        collection.setUpdatedAt(now);
        ShopCollection saved = collectionRepository.save(collection);
        return toResponse(saved, List.of());
    }

    @Transactional(readOnly = true)
    public List<ShopCollectionResponse> listShopCollections(String shopId, String ownerId) {
        Shop shop = shopService.requireOwnedShop(shopId, ownerId);
        List<ShopCollection> collections =
                collectionRepository.findByShopIdAndDeletedAtIsNullOrderByCreatedAtDesc(shop.getId());
        return hydrateCollections(collections, false);
    }

    @Transactional(readOnly = true)
    public List<ShopCollectionResponse> listPublicCollections(String shopId) {
        shopRepository.findByIdAndStatusAndDeletedAtIsNull(shopId, ShopService.STATUS_ACTIVE)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy cửa hàng."));
        List<ShopCollection> collections = collectionRepository
                .findByShopIdAndStatusAndDeletedAtIsNullOrderByCreatedAtDesc(shopId, STATUS_ACTIVE);
        return hydrateCollections(collections, true);
    }

    @Transactional
    public ShopCollectionResponse update(String collectionId, String ownerId, UpdateCollectionRequest req) {
        ShopCollection collection = collectionRepository.findByIdAndDeletedAtIsNull(collectionId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy bộ sưu tập."));
        shopService.requireOwnedShop(collection.getShopId(), ownerId);

        if (req.name() != null && !req.name().isBlank()) {
            collection.setName(req.name().trim());
        }
        if (req.description() != null) {
            collection.setDescription(req.description());
        }
        if (req.status() != null && !req.status().isBlank()) {
            collection.setStatus(normalizeStatus(req.status(), collection.getStatus()));
        }
        collection.setUpdatedAt(LocalDateTime.now(GlobalExceptionHandler.ZONE_VN));
        ShopCollection saved = collectionRepository.save(collection);
        return hydrateCollections(List.of(saved), false).get(0);
    }

    @Transactional
    public void delete(String collectionId, String ownerId) {
        ShopCollection collection = collectionRepository.findByIdAndDeletedAtIsNull(collectionId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy bộ sưu tập."));
        shopService.requireOwnedShop(collection.getShopId(), ownerId);

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        collection.setDeletedAt(now);
        collection.setStatus(STATUS_INACTIVE);
        collection.setUpdatedAt(now);
        collectionRepository.save(collection);
    }

    @Transactional
    public ShopCollectionResponse addProduct(String collectionId, String ownerId, AddCollectionProductRequest req) {
        ShopCollection collection = collectionRepository.findByIdAndDeletedAtIsNull(collectionId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy bộ sưu tập."));
        shopService.requireOwnedShop(collection.getShopId(), ownerId);

        Product product = productRepository.findByIdAndDeletedAtIsNull(req.productId().trim())
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm."));
        if (!product.getShopId().equals(collection.getShopId())) {
            throw ApiException.forbidden("Sản phẩm không thuộc cửa hàng của bộ sưu tập này.");
        }

        ShopCollectionItemId itemId = new ShopCollectionItemId(collectionId, product.getId());
        ShopCollectionItem item = itemRepository.findById(itemId)
                .orElse(new ShopCollectionItem(itemId, 0));
        item.setSortOrder(req.sortOrder() != null ? req.sortOrder() : 0);
        itemRepository.save(item);

        return hydrateCollections(List.of(collection), false).get(0);
    }

    @Transactional
    public void removeProduct(String collectionId, String productId, String ownerId) {
        ShopCollection collection = collectionRepository.findByIdAndDeletedAtIsNull(collectionId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy bộ sưu tập."));
        shopService.requireOwnedShop(collection.getShopId(), ownerId);

        itemRepository.deleteByIdCollectionIdAndIdProductId(collectionId, productId);
    }

    private List<ShopCollectionResponse> hydrateCollections(List<ShopCollection> collections, boolean activeProductsOnly) {
        if (collections.isEmpty()) {
            return List.of();
        }
        List<String> collectionIds = collections.stream().map(ShopCollection::getId).toList();
        List<ShopCollectionItem> items = itemRepository.findByIdCollectionIdInOrderBySortOrderAsc(collectionIds);

        Set<String> productIds = new HashSet<>();
        for (ShopCollectionItem item : items) {
            productIds.add(item.getId().getProductId());
        }
        Map<String, Product> productMap = new HashMap<>();
        if (!productIds.isEmpty()) {
            for (Product product : productRepository.findByIdInAndDeletedAtIsNull(productIds)) {
                productMap.put(product.getId(), product);
            }
        }

        Map<String, List<CollectionItemResponse>> itemsByCollection = new HashMap<>();
        for (ShopCollectionItem item : items) {
            Product product = productMap.get(item.getId().getProductId());
            if (product == null) {
                continue;
            }
            if (activeProductsOnly && !ProductService.STATUS_ACTIVE.equals(product.getStatus())) {
                continue;
            }
            itemsByCollection.computeIfAbsent(item.getId().getCollectionId(), k -> new ArrayList<>())
                    .add(new CollectionItemResponse(product.getId(), product.getName(), item.getSortOrder()));
        }

        List<ShopCollectionResponse> result = new ArrayList<>(collections.size());
        for (ShopCollection c : collections) {
            result.add(toResponse(c, itemsByCollection.getOrDefault(c.getId(), List.of())));
        }
        return result;
    }

    private ShopCollectionResponse toResponse(ShopCollection c, List<CollectionItemResponse> items) {
        return new ShopCollectionResponse(
                c.getId(),
                c.getShopId(),
                c.getName(),
                c.getDescription(),
                c.getStatus(),
                items,
                c.getCreatedAt(),
                c.getUpdatedAt()
        );
    }

    private String normalizeStatus(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String normalized = raw.trim().toUpperCase();
        if (!VALID_STATUSES.contains(normalized)) {
            throw ApiException.badRequest("Trạng thái bộ sưu tập không hợp lệ.");
        }
        return normalized;
    }
}
