package com.eeasyshopping.shopservice.service;

import com.eeasyshopping.shopservice.common.ApiException;
import com.eeasyshopping.shopservice.common.GlobalExceptionHandler;
import com.eeasyshopping.shopservice.domain.Shop;
import com.eeasyshopping.shopservice.dto.CreateShopRequest;
import com.eeasyshopping.shopservice.dto.ShopResponse;
import com.eeasyshopping.shopservice.dto.UpdateShopRequest;
import com.eeasyshopping.shopservice.dto.UpdateShopStatusRequest;
import com.eeasyshopping.shopservice.repository.ShopRepository;
import com.eeasyshopping.shopservice.security.AuthenticatedUser;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_SUSPENDED = "SUSPENDED";
    public static final String STATUS_CLOSED = "CLOSED";
    private static final Set<String> VALID_STATUSES = Set.of(STATUS_ACTIVE, STATUS_SUSPENDED, STATUS_CLOSED);

    private final ShopRepository shopRepository;
    private final AuditEventPublisher auditEventPublisher;

    public ShopService(ShopRepository shopRepository, AuditEventPublisher auditEventPublisher) {
        this.shopRepository = shopRepository;
        this.auditEventPublisher = auditEventPublisher;
    }

    @Transactional
    public ShopResponse createShop(AuthenticatedUser user, CreateShopRequest req) {
        if (!user.emailVerified()) {
            throw ApiException.forbidden("Email chưa được xác minh để tạo cửa hàng.");
        }
        if (shopRepository.existsByOwnerIdAndDeletedAtIsNull(user.userId())) {
            throw ApiException.conflict("Mỗi tài khoản chỉ được sở hữu một cửa hàng.");
        }

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        Shop shop = new Shop();
        shop.setId(UUID.randomUUID().toString());
        shop.setOwnerId(user.userId());
        shop.setName(req.name().trim());
        shop.setDescription(req.description());
        shop.setAddress(req.address().trim());
        shop.setPhone(req.phone().trim());
        shop.setLogoUrl(req.logoUrl());
        shop.setStatus(STATUS_ACTIVE);
        shop.setCreatedAt(now);
        shop.setUpdatedAt(now);

        Shop saved;
        try {
            saved = shopRepository.saveAndFlush(shop);
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("Mỗi tài khoản chỉ được sở hữu một cửa hàng.");
        }

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("shopId", saved.getId());
        metadata.put("shopName", saved.getName());
        auditEventPublisher.publish(
                "ShopCreated",
                user.userId(),
                firstRole(user, "SELLER"),
                "CREATE_SHOP",
                "SHOP",
                saved.getId(),
                "SUCCESS",
                metadata
        );
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ShopResponse getMyShop(String ownerId) {
        Shop shop = shopRepository.findByOwnerIdAndDeletedAtIsNull(ownerId)
                .orElseThrow(() -> ApiException.notFound("Bạn chưa có cửa hàng nào."));
        return toResponse(shop);
    }

    @Transactional
    public ShopResponse updateShop(String shopId, String ownerId, UpdateShopRequest req) {
        Shop shop = requireOwnedShop(shopId, ownerId);
        if (req.name() != null && !req.name().isBlank()) {
            shop.setName(req.name().trim());
        }
        if (req.description() != null) {
            shop.setDescription(req.description());
        }
        if (req.address() != null && !req.address().isBlank()) {
            shop.setAddress(req.address().trim());
        }
        if (req.phone() != null && !req.phone().isBlank()) {
            shop.setPhone(req.phone().trim());
        }
        if (req.logoUrl() != null) {
            shop.setLogoUrl(req.logoUrl());
        }
        shop.setUpdatedAt(LocalDateTime.now(GlobalExceptionHandler.ZONE_VN));
        return toResponse(shopRepository.save(shop));
    }

    @Transactional
    public ShopResponse updateShopStatus(String shopId, UpdateShopStatusRequest req, AuthenticatedUser actor) {
        String normalized = req.status().trim().toUpperCase();
        if (!VALID_STATUSES.contains(normalized)) {
            throw ApiException.badRequest("Trạng thái cửa hàng không hợp lệ.");
        }
        Shop shop = shopRepository.findByIdAndDeletedAtIsNull(shopId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy cửa hàng."));
        String previousStatus = shop.getStatus();
        shop.setStatus(normalized);
        shop.setUpdatedAt(LocalDateTime.now(GlobalExceptionHandler.ZONE_VN));
        Shop saved = shopRepository.save(shop);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("previousStatus", previousStatus);
        metadata.put("newStatus", normalized);
        auditEventPublisher.publish(
                "ShopStatusChanged",
                actor.userId(),
                firstRole(actor, "ADMIN"),
                "UPDATE_SHOP_STATUS",
                "SHOP",
                saved.getId(),
                "SUCCESS",
                metadata
        );
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ShopResponse getPublicShop(String shopId) {
        Shop shop = shopRepository.findByIdAndStatusAndDeletedAtIsNull(shopId, STATUS_ACTIVE)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy cửa hàng."));
        return toResponse(shop);
    }

    @Transactional(readOnly = true)
    public Shop requireOwnedShop(String shopId, String ownerId) {
        Shop shop = shopRepository.findByIdAndDeletedAtIsNull(shopId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy cửa hàng."));
        if (!shop.getOwnerId().equals(ownerId)) {
            throw ApiException.forbidden("Bạn không có quyền thao tác trên cửa hàng này.");
        }
        return shop;
    }

    public ShopResponse toResponse(Shop shop) {
        return new ShopResponse(
                shop.getId(),
                shop.getOwnerId(),
                shop.getName(),
                shop.getDescription(),
                shop.getAddress(),
                shop.getPhone(),
                shop.getLogoUrl(),
                shop.getStatus(),
                shop.getCreatedAt(),
                shop.getUpdatedAt()
        );
    }

    private String firstRole(AuthenticatedUser user, String fallback) {
        if (user.roles() == null || user.roles().isEmpty()) {
            return fallback;
        }
        return user.roles().get(0);
    }
}
