package com.eeasyshopping.cartservice.service;

import com.eeasyshopping.cartservice.client.ShopClient;
import com.eeasyshopping.cartservice.client.ShopSkuInfo;
import com.eeasyshopping.cartservice.common.ApiException;
import com.eeasyshopping.cartservice.domain.AvailabilityStatus;
import com.eeasyshopping.cartservice.domain.Cart;
import com.eeasyshopping.cartservice.domain.CartItem;
import com.eeasyshopping.cartservice.domain.SkuVerificationStatus;
import com.eeasyshopping.cartservice.dto.AddCartItemRequest;
import com.eeasyshopping.cartservice.dto.CartItemResponse;
import com.eeasyshopping.cartservice.dto.CartResponse;
import com.eeasyshopping.cartservice.dto.SelectedCartItemResponse;
import com.eeasyshopping.cartservice.dto.SelectedItemsResponse;
import com.eeasyshopping.cartservice.dto.UpdateCartItemRequest;
import com.eeasyshopping.cartservice.repository.CartItemRepository;
import com.eeasyshopping.cartservice.repository.CartRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CartService {

    private static final Logger LOG = LoggerFactory.getLogger(CartService.class);
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_ITEM_QUANTITY = 100;
    private static final int MAX_RETRY_ATTEMPTS = 3;

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ShopClient shopClient;
    private final TransactionTemplate transactionTemplate;

    public CartService(
            CartRepository cartRepository,
            CartItemRepository cartItemRepository,
            ShopClient shopClient,
            TransactionTemplate transactionTemplate
    ) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.shopClient = shopClient;
        this.transactionTemplate = transactionTemplate;
    }

    @Transactional(readOnly = true)
    public CartResponse getCart(String ownerId) {
        Cart cart = cartRepository.findByOwnerId(ownerId).orElse(null);
        if (cart == null) {
            return new CartResponse(null, List.of());
        }
        List<ItemSnapshot> items = loadActiveItemSnapshots(cart.getId());
        return enrichSnapshot(new CartSnapshot(cart.getId(), items));
    }

    public CartResponse addItem(String ownerId, AddCartItemRequest request) {
        String skuId = request.skuId().toString();
        int requestedQty = request.quantity();
        verifySkuSellable(skuId);

        CartSnapshot committed = null;
        for (int attempt = 1; attempt <= MAX_RETRY_ATTEMPTS; attempt++) {
            try {
                committed = transactionTemplate.execute(
                        status -> executeAddItemInTx(ownerId, skuId, requestedQty)
                );
                break;
            } catch (DataIntegrityViolationException | ConcurrencyFailureException ex) {
                LOG.warn("Concurrent conflict on addItem attempt {}/{} for owner {}: {}",
                        attempt, MAX_RETRY_ATTEMPTS, ownerId, ex.getMessage());
                if (attempt == MAX_RETRY_ATTEMPTS) {
                    throw new ApiException(
                            HttpStatus.CONFLICT,
                            "CONFLICT",
                            "Xung đột cập nhật giỏ hàng, vui lòng thử lại."
                    );
                }
            }
        }
        return enrichSnapshot(committed);
    }

    public CartResponse updateItemQuantity(String ownerId, UUID itemIdUuid, UpdateCartItemRequest request) {
        String itemId = itemIdUuid.toString();
        int newQuantity = request.quantity();
        long expectedVersion = request.expectedVersion();

        ItemSnapshot current = transactionTemplate.execute(status -> {
            CartItem item = cartItemRepository.findActiveByIdAndOwnerId(itemId, ownerId)
                    .orElseThrow(() -> new ApiException(
                            HttpStatus.NOT_FOUND,
                            "NOT_FOUND",
                            "Không tìm thấy sản phẩm trong giỏ hàng."
                    ));
            return new ItemSnapshot(item.getId(), item.getCart().getId(), item.getSkuId(),
                    item.getQuantity(), item.getVersion());
        });

        if (current.version() != expectedVersion) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "CONFLICT",
                    "Phiên bản sản phẩm trong giỏ hàng đã thay đổi, vui lòng tải lại."
            );
        }

        if (current.quantity() == newQuantity) {
            CartSnapshot currentSnapshot = transactionTemplate.execute(
                    status -> new CartSnapshot(current.cartId(), loadActiveItemSnapshots(current.cartId()))
            );
            return enrichSnapshot(currentSnapshot);
        }

        if (newQuantity > current.quantity()) {
            verifySkuSellable(current.skuId());
        }

        CartSnapshot committed = transactionTemplate.execute(status -> {
            LocalDateTime now = LocalDateTime.now(ZONE_VN);
            int updated = cartItemRepository.updateQuantityWithCas(
                    itemId, current.cartId(), newQuantity, expectedVersion, now
            );
            if (updated == 0) {
                boolean stillActive = cartItemRepository.findActiveByIdAndOwnerId(itemId, ownerId).isPresent();
                if (!stillActive) {
                    throw new ApiException(
                            HttpStatus.NOT_FOUND,
                            "NOT_FOUND",
                            "Không tìm thấy sản phẩm trong giỏ hàng."
                    );
                }
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "CONFLICT",
                        "Phiên bản sản phẩm trong giỏ hàng đã thay đổi, vui lòng tải lại."
                );
            }
            cartRepository.touchUpdatedAt(current.cartId(), now);
            return new CartSnapshot(current.cartId(), loadActiveItemSnapshots(current.cartId()));
        });

        return enrichSnapshot(committed);
    }

    public void deleteItem(String ownerId, UUID itemIdUuid) {
        String itemId = itemIdUuid.toString();
        transactionTemplate.executeWithoutResult(status -> {
            CartItem item = cartItemRepository.findByIdAndOwnerId(itemId, ownerId)
                    .orElseThrow(() -> new ApiException(
                            HttpStatus.NOT_FOUND,
                            "NOT_FOUND",
                            "Không tìm thấy sản phẩm trong giỏ hàng."
                    ));
            if (item.getDeletedAt() != null) {
                return;
            }
            LocalDateTime now = LocalDateTime.now(ZONE_VN);
            String cartId = item.getCart().getId();
            cartItemRepository.softDeleteByIdAndCartId(itemId, cartId, now);
            cartRepository.touchUpdatedAt(cartId, now);
        });
    }

    public void clearCart(String ownerId) {
        transactionTemplate.executeWithoutResult(status -> {
            Cart cart = cartRepository.findByOwnerId(ownerId).orElse(null);
            if (cart == null) {
                return;
            }
            LocalDateTime now = LocalDateTime.now(ZONE_VN);
            int deleted = cartItemRepository.softDeleteAllByCartId(cart.getId(), now);
            if (deleted > 0) {
                cartRepository.touchUpdatedAt(cart.getId(), now);
            }
        });
    }

    @Transactional(readOnly = true)
    public SelectedItemsResponse getSelectedItems(UUID userIdUuid, List<UUID> ids) {
        String ownerId = userIdUuid.toString();
        Set<String> distinctIds = new LinkedHashSet<>();
        for (UUID id : ids) {
            distinctIds.add(id.toString());
        }

        List<CartItem> items = cartItemRepository.findActiveByIdsAndOwnerId(distinctIds, ownerId);
        if (items.size() != distinctIds.size()) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "NOT_FOUND",
                    "Một hoặc nhiều sản phẩm được chọn không tồn tại hoặc không thuộc giỏ hàng."
            );
        }

        List<SelectedCartItemResponse> selected = items.stream()
                .map(ci -> new SelectedCartItemResponse(
                        ci.getId(),
                        ci.getSkuId(),
                        ci.getQuantity(),
                        ci.getVersion()
                ))
                .toList();
        return new SelectedItemsResponse(ownerId, selected);
    }

    private CartSnapshot executeAddItemInTx(String ownerId, String skuId, int requestedQty) {
        LocalDateTime now = LocalDateTime.now(ZONE_VN);
        Cart cart = cartRepository.findByOwnerIdForUpdate(ownerId).orElse(null);
        String cartId;
        if (cart == null) {
            cartId = UUID.randomUUID().toString();
            cart = Cart.builder()
                    .id(cartId)
                    .ownerId(ownerId)
                    .createdAt(now)
                    .updatedAt(now)
                    .build();
            cartRepository.saveAndFlush(cart);
        } else {
            cartId = cart.getId();
        }

        CartItem existing = cartItemRepository.findActiveByCartIdAndSkuId(cartId, skuId).orElse(null);
        if (existing != null) {
            if (existing.getQuantity() + requestedQty > MAX_ITEM_QUANTITY) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "CONFLICT",
                        "Tổng số lượng của mỗi sản phẩm trong giỏ hàng không được vượt quá 100."
                );
            }
            int updated = cartItemRepository.addQuantityAtomically(existing.getId(), requestedQty, now);
            if (updated == 0) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "CONFLICT",
                        "Tổng số lượng của mỗi sản phẩm trong giỏ hàng không được vượt quá 100."
                );
            }
        } else {
            CartItem newItem = CartItem.builder()
                    .id(UUID.randomUUID().toString())
                    .cart(cart)
                    .skuId(skuId)
                    .quantity(requestedQty)
                    .version(0L)
                    .createdAt(now)
                    .updatedAt(now)
                    .deletedAt(null)
                    .build();
            cartItemRepository.saveAndFlush(newItem);
        }

        cartRepository.touchUpdatedAt(cartId, now);
        return new CartSnapshot(cartId, loadActiveItemSnapshots(cartId));
    }

    private List<ItemSnapshot> loadActiveItemSnapshots(String cartId) {
        return cartItemRepository.findByCartIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(cartId)
                .stream()
                .map(ci -> new ItemSnapshot(
                        ci.getId(),
                        cartId,
                        ci.getSkuId(),
                        ci.getQuantity(),
                        ci.getVersion()
                ))
                .toList();
    }

    private void verifySkuSellable(String skuId) {
        Map<String, ShopSkuInfo> infos = safeBatchGetSkus(List.of(skuId));
        ShopSkuInfo info = infos.getOrDefault(
                skuId,
                new ShopSkuInfo(skuId, SkuVerificationStatus.UNVERIFIED, null)
        );
        switch (info.status()) {
            case CONFIRMED_SELLABLE -> {
                // Allowed to proceed
            }
            case CONFIRMED_UNSELLABLE, CONFIRMED_MISSING -> throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "UNPROCESSABLE_ENTITY",
                    "Sản phẩm không tồn tại hoặc đã ngừng bán."
            );
            case UNVERIFIED -> throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "SERVICE_UNAVAILABLE",
                    "Không thể xác minh trạng thái sản phẩm từ Shop Service."
            );
        }
    }

    private CartResponse enrichSnapshot(CartSnapshot snapshot) {
        if (snapshot == null) {
            return new CartResponse(null, List.of());
        }
        List<ItemSnapshot> items = snapshot.items();
        if (items.isEmpty()) {
            return new CartResponse(snapshot.cartId(), List.of());
        }
        Set<String> skuIds = new LinkedHashSet<>();
        for (ItemSnapshot item : items) {
            skuIds.add(item.skuId());
        }
        Map<String, ShopSkuInfo> skuInfos = safeBatchGetSkus(skuIds);
        List<CartItemResponse> responses = new ArrayList<>(items.size());
        for (ItemSnapshot item : items) {
            ShopSkuInfo info = skuInfos.getOrDefault(
                    item.skuId(),
                    new ShopSkuInfo(item.skuId(), SkuVerificationStatus.UNVERIFIED, null)
            );
            responses.add(toItemResponse(item, info));
        }
        return new CartResponse(snapshot.cartId(), responses);
    }

    private Map<String, ShopSkuInfo> safeBatchGetSkus(java.util.Collection<String> skuIds) {
        try {
            Map<String, ShopSkuInfo> response = shopClient.batchGetSkus(skuIds);
            return response != null ? response : Map.of();
        } catch (Exception ex) {
            LOG.warn("ShopClient threw exception during batchGetSkus: {}", ex.getMessage());
            return Map.of();
        }
    }

    private CartItemResponse toItemResponse(ItemSnapshot item, ShopSkuInfo info) {
        AvailabilityStatus availabilityStatus = switch (info.status()) {
            case CONFIRMED_SELLABLE -> AvailabilityStatus.AVAILABLE;
            case CONFIRMED_UNSELLABLE, CONFIRMED_MISSING -> AvailabilityStatus.UNAVAILABLE;
            case UNVERIFIED -> AvailabilityStatus.UNKNOWN;
        };

        BigDecimal price = info.currentPrice();
        boolean priceUnavailable = info.status() == SkuVerificationStatus.UNVERIFIED
                || price == null
                || price.compareTo(BigDecimal.ZERO) < 0;
        BigDecimal estimatedPrice = priceUnavailable ? null : price;

        return new CartItemResponse(
                item.itemId(),
                item.skuId(),
                item.quantity(),
                item.version(),
                availabilityStatus,
                priceUnavailable,
                estimatedPrice
        );
    }

    private record ItemSnapshot(
            String itemId,
            String cartId,
            String skuId,
            int quantity,
            long version
    ) {
    }

    private record CartSnapshot(
            String cartId,
            List<ItemSnapshot> items
    ) {
    }
}
