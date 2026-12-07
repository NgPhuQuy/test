package com.eeasyshopping.shopservice.service;

import com.eeasyshopping.shopservice.common.ApiException;
import com.eeasyshopping.shopservice.common.GlobalExceptionHandler;
import com.eeasyshopping.shopservice.domain.Inventory;
import com.eeasyshopping.shopservice.domain.InventoryReservation;
import com.eeasyshopping.shopservice.domain.Product;
import com.eeasyshopping.shopservice.domain.Shop;
import com.eeasyshopping.shopservice.domain.Sku;
import com.eeasyshopping.shopservice.dto.CreateReservationRequest;
import com.eeasyshopping.shopservice.dto.ReservationActionResponse;
import com.eeasyshopping.shopservice.dto.ReservationItemRequest;
import com.eeasyshopping.shopservice.dto.ReservationItemResponse;
import com.eeasyshopping.shopservice.dto.ReservationResponse;
import com.eeasyshopping.shopservice.dto.SkuBatchGetRequest;
import com.eeasyshopping.shopservice.dto.SkuBatchGetResponse;
import com.eeasyshopping.shopservice.dto.SkuBatchItemResponse;
import com.eeasyshopping.shopservice.repository.InventoryRepository;
import com.eeasyshopping.shopservice.repository.InventoryReservationRepository;
import com.eeasyshopping.shopservice.repository.ProductRepository;
import com.eeasyshopping.shopservice.repository.ShopRepository;
import com.eeasyshopping.shopservice.repository.SkuRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryReservationService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_COMMITTED = "COMMITTED";
    public static final String STATUS_RELEASED = "RELEASED";
    public static final String STATUS_EXPIRED = "EXPIRED";
    public static final String STATUS_RESTOCKED = "RESTOCKED";

    private static final Logger LOG = LoggerFactory.getLogger(InventoryReservationService.class);

    private final SkuRepository skuRepository;
    private final ProductRepository productRepository;
    private final ShopRepository shopRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryReservationRepository reservationRepository;
    private final long ttlMinutes;

    public InventoryReservationService(
            SkuRepository skuRepository,
            ProductRepository productRepository,
            ShopRepository shopRepository,
            InventoryRepository inventoryRepository,
            InventoryReservationRepository reservationRepository,
            @Value("${app.reservation.ttl-minutes:15}") long ttlMinutes
    ) {
        this.skuRepository = skuRepository;
        this.productRepository = productRepository;
        this.shopRepository = shopRepository;
        this.inventoryRepository = inventoryRepository;
        this.reservationRepository = reservationRepository;
        this.ttlMinutes = ttlMinutes;
    }

    @Transactional(readOnly = true)
    public SkuBatchGetResponse batchGetSkus(SkuBatchGetRequest req) {
        List<String> requestedIds = req.skuIds().stream()
                .map(String::trim)
                .toList();

        List<Sku> skus = skuRepository.findByIdInAndDeletedAtIsNull(requestedIds);
        Map<String, Sku> skuMap = new HashMap<>();
        Set<String> productIds = new HashSet<>();
        for (Sku sku : skus) {
            skuMap.put(sku.getId(), sku);
            productIds.add(sku.getProductId());
        }

        Map<String, Product> productMap = new HashMap<>();
        Set<String> shopIds = new HashSet<>();
        if (!productIds.isEmpty()) {
            for (Product product : productRepository.findByIdInAndDeletedAtIsNull(productIds)) {
                productMap.put(product.getId(), product);
                shopIds.add(product.getShopId());
            }
        }

        Map<String, Shop> shopMap = new HashMap<>();
        if (!shopIds.isEmpty()) {
            for (Shop shop : shopRepository.findByIdInAndDeletedAtIsNull(shopIds)) {
                shopMap.put(shop.getId(), shop);
            }
        }

        Map<String, Inventory> invMap = new HashMap<>();
        if (!skuMap.isEmpty()) {
            for (Inventory inv : inventoryRepository.findBySkuIdIn(skuMap.keySet())) {
                invMap.put(inv.getSkuId(), inv);
            }
        }

        List<SkuBatchItemResponse> items = new ArrayList<>(requestedIds.size());
        for (String skuId : requestedIds) {
            Sku sku = skuMap.get(skuId);
            if (sku == null) {
                items.add(new SkuBatchItemResponse(
                        skuId, false, false, null, 0, null, null, null, null, null
                ));
                continue;
            }
            Product product = productMap.get(sku.getProductId());
            Shop shop = product != null ? shopMap.get(product.getShopId()) : null;
            boolean sellable = isSellable(sku, product, shop);
            Inventory inv = invMap.get(skuId);
            int availableStock = inv != null ? Math.max(0, inv.getStockQuantity() - inv.getReservedQuantity()) : 0;

            items.add(new SkuBatchItemResponse(
                    skuId,
                    true,
                    sellable,
                    sku.getPrice(),
                    availableStock,
                    sku.getSkuCode(),
                    product != null ? product.getName() : null,
                    sku.getVariantDescription(),
                    shop != null ? shop.getId() : null,
                    shop != null ? shop.getName() : null
            ));
        }

        return new SkuBatchGetResponse(items);
    }

    @Transactional
    public ReservationResponse reserve(CreateReservationRequest req) {
        String idempotencyKey = req.idempotencyKey().trim();
        List<InventoryReservation> existing = reservationRepository
                .findByIdempotencyKeyOrderBySkuIdAsc(idempotencyKey);
        if (!existing.isEmpty()) {
            String existingStatus = existing.get(0).getStatus();
            if (!STATUS_ACTIVE.equals(existingStatus)) {
                throw ApiException.conflict("Khóa idempotency đã ở trạng thái " + existingStatus + ".");
            }
            return buildReservationResponse(idempotencyKey, existing);
        }

        // Aggregate and sort SKU IDs alphabetically to prevent DB lock deadlocks.
        Map<String, Integer> qtyBySku = new TreeMap<>();
        for (ReservationItemRequest item : req.items()) {
            String skuId = item.skuId().trim();
            qtyBySku.merge(skuId, item.quantity(), Integer::sum);
        }
        List<String> sortedSkuIds = new ArrayList<>(qtyBySku.keySet());

        List<Inventory> lockedInventories = inventoryRepository.findAllBySkuIdInForUpdate(sortedSkuIds);
        Map<String, Inventory> invMap = new HashMap<>();
        for (Inventory inv : lockedInventories) {
            invMap.put(inv.getSkuId(), inv);
        }

        Map<String, Sku> skuMap = new HashMap<>();
        Set<String> productIds = new HashSet<>();
        for (Sku sku : skuRepository.findByIdInAndDeletedAtIsNull(sortedSkuIds)) {
            skuMap.put(sku.getId(), sku);
            productIds.add(sku.getProductId());
        }

        Map<String, Product> productMap = new HashMap<>();
        Set<String> shopIds = new HashSet<>();
        if (!productIds.isEmpty()) {
            for (Product product : productRepository.findByIdInAndDeletedAtIsNull(productIds)) {
                productMap.put(product.getId(), product);
                shopIds.add(product.getShopId());
            }
        }

        Map<String, Shop> shopMap = new HashMap<>();
        if (!shopIds.isEmpty()) {
            for (Shop shop : shopRepository.findByIdInAndDeletedAtIsNull(shopIds)) {
                shopMap.put(shop.getId(), shop);
            }
        }

        // Validate all SKUs exist and are sellable (422) before checking stock (409).
        for (String skuId : sortedSkuIds) {
            Sku sku = skuMap.get(skuId);
            Product product = sku != null ? productMap.get(sku.getProductId()) : null;
            Shop shop = product != null ? shopMap.get(product.getShopId()) : null;
            if (!isSellable(sku, product, shop)) {
                throw ApiException.unprocessable("Sản phẩm hoặc SKU không tồn tại hoặc đã ngừng bán: " + skuId);
            }
        }

        for (String skuId : sortedSkuIds) {
            int requestedQty = qtyBySku.get(skuId);
            Inventory inv = invMap.get(skuId);
            int available = inv != null ? (inv.getStockQuantity() - inv.getReservedQuantity()) : 0;
            if (available < requestedQty) {
                Sku sku = skuMap.get(skuId);
                throw ApiException.conflict("Số lượng tồn kho không đủ cho SKU: " + sku.getSkuCode());
            }
        }

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        LocalDateTime expiresAt = now.plusMinutes(ttlMinutes);
        String orderId = (req.orderId() == null || req.orderId().isBlank()) ? null : req.orderId().trim();

        List<InventoryReservation> reservations = new ArrayList<>(sortedSkuIds.size());
        List<ReservationItemResponse> itemResponses = new ArrayList<>(sortedSkuIds.size());
        for (String skuId : sortedSkuIds) {
            int qty = qtyBySku.get(skuId);
            Inventory inv = invMap.get(skuId);
            inv.setReservedQuantity(inv.getReservedQuantity() + qty);
            inv.setUpdatedAt(now);

            InventoryReservation res = new InventoryReservation();
            res.setId(UUID.randomUUID().toString());
            res.setIdempotencyKey(idempotencyKey);
            res.setOrderId(orderId);
            res.setSkuId(skuId);
            res.setQuantity(qty);
            res.setStatus(STATUS_ACTIVE);
            res.setExpiresAt(expiresAt);
            res.setCreatedAt(now);
            res.setUpdatedAt(now);
            reservations.add(res);

            Sku sku = skuMap.get(skuId);
            Product product = productMap.get(sku.getProductId());
            Shop shop = shopMap.get(product.getShopId());
            itemResponses.add(new ReservationItemResponse(
                    sku.getId(),
                    sku.getSkuCode(),
                    product.getName(),
                    sku.getVariantDescription(),
                    sku.getPrice(),
                    qty,
                    shop.getId(),
                    shop.getName()
            ));
        }

        inventoryRepository.saveAll(lockedInventories);
        reservationRepository.saveAll(reservations);
        return new ReservationResponse(idempotencyKey, STATUS_ACTIVE, expiresAt, itemResponses);
    }

    @Transactional
    public ReservationActionResponse commit(String idempotencyKey) {
        String key = idempotencyKey.trim();
        List<InventoryReservation> reservations = reservationRepository.findByIdempotencyKeyOrderBySkuIdAsc(key);
        if (reservations.isEmpty()) {
            throw ApiException.notFound("Không tìm thấy yêu cầu giữ hàng.");
        }
        String currentStatus = reservations.get(0).getStatus();
        if (STATUS_COMMITTED.equals(currentStatus)) {
            return new ReservationActionResponse(key, STATUS_COMMITTED);
        }
        if (!STATUS_ACTIVE.equals(currentStatus)) {
            throw ApiException.conflict("Đặt giữ hàng đã ở trạng thái " + currentStatus + ", không thể xác nhận.");
        }

        List<Inventory> lockedInventories = lockInventoriesSorted(reservations);
        Map<String, Inventory> invMap = toInventoryMap(lockedInventories);

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        int transitioned = 0;
        for (InventoryReservation res : reservations) {
            int updated = reservationRepository.transitionStatusIfExpected(
                    res.getId(), STATUS_ACTIVE, STATUS_COMMITTED, now
            );
            if (updated == 1) {
                transitioned++;
                Inventory inv = invMap.get(res.getSkuId());
                if (inv != null) {
                    inv.setStockQuantity(Math.max(0, inv.getStockQuantity() - res.getQuantity()));
                    inv.setReservedQuantity(Math.max(0, inv.getReservedQuantity() - res.getQuantity()));
                    inv.setUpdatedAt(now);
                }
            }
        }

        if (transitioned == 0) {
            List<InventoryReservation> current = reservationRepository.findByIdempotencyKeyOrderBySkuIdAsc(key);
            boolean allCommitted = !current.isEmpty()
                    && current.stream().allMatch(r -> STATUS_COMMITTED.equals(r.getStatus()));
            if (allCommitted) {
                return new ReservationActionResponse(key, STATUS_COMMITTED);
            }
            throw ApiException.conflict("Đặt giữ hàng không thể xác nhận do trạng thái đã thay đổi.");
        }

        inventoryRepository.saveAll(lockedInventories);
        return new ReservationActionResponse(key, STATUS_COMMITTED);
    }

    @Transactional
    public ReservationActionResponse release(String idempotencyKey) {
        String key = idempotencyKey.trim();
        List<InventoryReservation> reservations = reservationRepository.findByIdempotencyKeyOrderBySkuIdAsc(key);
        if (reservations.isEmpty()) {
            throw ApiException.notFound("Không tìm thấy yêu cầu giữ hàng.");
        }
        String currentStatus = reservations.get(0).getStatus();
        if (STATUS_RELEASED.equals(currentStatus) || STATUS_EXPIRED.equals(currentStatus)) {
            return new ReservationActionResponse(key, currentStatus);
        }
        if (!STATUS_ACTIVE.equals(currentStatus)) {
            throw ApiException.conflict("Đặt giữ hàng đã ở trạng thái " + currentStatus + ", không thể nhả hàng.");
        }

        List<Inventory> lockedInventories = lockInventoriesSorted(reservations);
        Map<String, Inventory> invMap = toInventoryMap(lockedInventories);

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        int transitioned = 0;
        for (InventoryReservation res : reservations) {
            int updated = reservationRepository.transitionStatusIfExpected(
                    res.getId(), STATUS_ACTIVE, STATUS_RELEASED, now
            );
            if (updated == 1) {
                transitioned++;
                Inventory inv = invMap.get(res.getSkuId());
                if (inv != null) {
                    inv.setReservedQuantity(Math.max(0, inv.getReservedQuantity() - res.getQuantity()));
                    inv.setUpdatedAt(now);
                }
            }
        }

        if (transitioned == 0) {
            List<InventoryReservation> current = reservationRepository.findByIdempotencyKeyOrderBySkuIdAsc(key);
            if (!current.isEmpty()) {
                String latestStatus = current.get(0).getStatus();
                if (STATUS_RELEASED.equals(latestStatus) || STATUS_EXPIRED.equals(latestStatus)) {
                    return new ReservationActionResponse(key, latestStatus);
                }
            }
            throw ApiException.conflict("Đặt giữ hàng không thể nhả hàng do trạng thái đã thay đổi.");
        }

        inventoryRepository.saveAll(lockedInventories);
        return new ReservationActionResponse(key, STATUS_RELEASED);
    }

    @Transactional
    public ReservationActionResponse restock(String idempotencyKey) {
        String key = idempotencyKey.trim();
        List<InventoryReservation> reservations = reservationRepository.findByIdempotencyKeyOrderBySkuIdAsc(key);
        if (reservations.isEmpty()) {
            throw ApiException.notFound("Không tìm thấy yêu cầu giữ hàng.");
        }
        String currentStatus = reservations.get(0).getStatus();
        if (STATUS_RESTOCKED.equals(currentStatus)
                || STATUS_RELEASED.equals(currentStatus)
                || STATUS_EXPIRED.equals(currentStatus)) {
            return new ReservationActionResponse(key, currentStatus);
        }
        if (!STATUS_COMMITTED.equals(currentStatus)) {
            throw ApiException.conflict("Đặt giữ hàng đang ở trạng thái " + currentStatus + ", không thể hoàn nhập kho.");
        }

        List<Inventory> lockedInventories = lockInventoriesSorted(reservations);
        Map<String, Inventory> invMap = toInventoryMap(lockedInventories);

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        int transitioned = 0;
        for (InventoryReservation res : reservations) {
            int updated = reservationRepository.transitionStatusIfExpected(
                    res.getId(), STATUS_COMMITTED, STATUS_RESTOCKED, now
            );
            if (updated == 1) {
                transitioned++;
                Inventory inv = invMap.get(res.getSkuId());
                if (inv != null) {
                    inv.setStockQuantity(inv.getStockQuantity() + res.getQuantity());
                    inv.setUpdatedAt(now);
                }
            }
        }

        if (transitioned == 0) {
            List<InventoryReservation> current = reservationRepository.findByIdempotencyKeyOrderBySkuIdAsc(key);
            if (!current.isEmpty()) {
                String latestStatus = current.get(0).getStatus();
                if (STATUS_RESTOCKED.equals(latestStatus)
                        || STATUS_RELEASED.equals(latestStatus)
                        || STATUS_EXPIRED.equals(latestStatus)) {
                    return new ReservationActionResponse(key, latestStatus);
                }
            }
            throw ApiException.conflict("Đặt giữ hàng không thể hoàn nhập kho do trạng thái đã thay đổi.");
        }

        inventoryRepository.saveAll(lockedInventories);
        return new ReservationActionResponse(key, STATUS_RESTOCKED);
    }

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void expireStaleReservations() {
        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        List<InventoryReservation> expired = reservationRepository
                .findByStatusAndExpiresAtBeforeOrderBySkuIdAsc(STATUS_ACTIVE, now);
        if (expired.isEmpty()) {
            return;
        }

        List<Inventory> lockedInventories = lockInventoriesSorted(expired);
        Map<String, Inventory> invMap = toInventoryMap(lockedInventories);

        int transitioned = 0;
        for (InventoryReservation res : expired) {
            int updated = reservationRepository.transitionStatusIfExpected(
                    res.getId(), STATUS_ACTIVE, STATUS_EXPIRED, now
            );
            if (updated == 1) {
                transitioned++;
                Inventory inv = invMap.get(res.getSkuId());
                if (inv != null) {
                    inv.setReservedQuantity(Math.max(0, inv.getReservedQuantity() - res.getQuantity()));
                    inv.setUpdatedAt(now);
                }
            }
        }

        if (transitioned > 0) {
            inventoryRepository.saveAll(lockedInventories);
            LOG.info("Expired {} stale inventory reservation rows", transitioned);
        }
    }

    private List<Inventory> lockInventoriesSorted(List<InventoryReservation> reservations) {
        List<String> sortedSkuIds = reservations.stream()
                .map(InventoryReservation::getSkuId)
                .distinct()
                .sorted()
                .toList();
        return inventoryRepository.findAllBySkuIdInForUpdate(sortedSkuIds);
    }

    private Map<String, Inventory> toInventoryMap(List<Inventory> inventories) {
        Map<String, Inventory> invMap = new HashMap<>();
        for (Inventory inv : inventories) {
            invMap.put(inv.getSkuId(), inv);
        }
        return invMap;
    }

    private ReservationResponse buildReservationResponse(
            String idempotencyKey,
            List<InventoryReservation> reservations
    ) {
        List<String> skuIds = reservations.stream().map(InventoryReservation::getSkuId).toList();
        Map<String, Sku> skuMap = new HashMap<>();
        Set<String> productIds = new HashSet<>();
        for (Sku sku : skuRepository.findAllById(skuIds)) {
            skuMap.put(sku.getId(), sku);
            productIds.add(sku.getProductId());
        }
        Map<String, Product> productMap = new HashMap<>();
        Set<String> shopIds = new HashSet<>();
        for (Product product : productRepository.findAllById(productIds)) {
            productMap.put(product.getId(), product);
            shopIds.add(product.getShopId());
        }
        Map<String, Shop> shopMap = new HashMap<>();
        for (Shop shop : shopRepository.findAllById(shopIds)) {
            shopMap.put(shop.getId(), shop);
        }

        List<ReservationItemResponse> items = new ArrayList<>(reservations.size());
        for (InventoryReservation res : reservations) {
            Sku sku = skuMap.get(res.getSkuId());
            Product product = sku != null ? productMap.get(sku.getProductId()) : null;
            Shop shop = product != null ? shopMap.get(product.getShopId()) : null;
            items.add(new ReservationItemResponse(
                    res.getSkuId(),
                    sku != null ? sku.getSkuCode() : null,
                    product != null ? product.getName() : null,
                    sku != null ? sku.getVariantDescription() : null,
                    sku != null ? sku.getPrice() : null,
                    res.getQuantity(),
                    shop != null ? shop.getId() : null,
                    shop != null ? shop.getName() : null
            ));
        }

        return new ReservationResponse(
                idempotencyKey,
                reservations.get(0).getStatus(),
                reservations.get(0).getExpiresAt(),
                items
        );
    }

    private boolean isSellable(Sku sku, Product product, Shop shop) {
        return sku != null
                && sku.getDeletedAt() == null
                && ProductService.STATUS_ACTIVE.equals(sku.getStatus())
                && product != null
                && product.getDeletedAt() == null
                && ProductService.STATUS_ACTIVE.equals(product.getStatus())
                && shop != null
                && shop.getDeletedAt() == null
                && ShopService.STATUS_ACTIVE.equals(shop.getStatus());
    }
}
