package com.eeasyshopping.shopservice.service;

import com.eeasyshopping.shopservice.common.ApiException;
import com.eeasyshopping.shopservice.common.GlobalExceptionHandler;
import com.eeasyshopping.shopservice.domain.SellerApplication;
import com.eeasyshopping.shopservice.dto.CreateSellerApplicationRequest;
import com.eeasyshopping.shopservice.dto.RejectSellerApplicationRequest;
import com.eeasyshopping.shopservice.dto.SellerApplicationResponse;
import com.eeasyshopping.shopservice.repository.SellerApplicationRepository;
import com.eeasyshopping.shopservice.security.AuthenticatedUser;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SellerApplicationService {

    public static final String STATUS_UNDER_REVIEW = "UNDER_REVIEW";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";

    private final SellerApplicationRepository repository;
    private final AuthIntegrationClient authIntegrationClient;
    private final AuditEventPublisher auditEventPublisher;
    private final TransactionTemplate txTemplate;

    public SellerApplicationService(
            SellerApplicationRepository repository,
            AuthIntegrationClient authIntegrationClient,
            AuditEventPublisher auditEventPublisher,
            PlatformTransactionManager transactionManager
    ) {
        this.repository = repository;
        this.authIntegrationClient = authIntegrationClient;
        this.auditEventPublisher = auditEventPublisher;
        this.txTemplate = new TransactionTemplate(transactionManager);
    }

    @Transactional
    public SellerApplicationResponse create(AuthenticatedUser user, CreateSellerApplicationRequest req) {
        if (!user.emailVerified()) {
            throw ApiException.forbidden("Email chưa được xác minh để đăng ký bán hàng.");
        }
        boolean hasExisting = repository.existsByUserIdAndStatusInAndDeletedAtIsNull(
                user.userId(),
                List.of(STATUS_UNDER_REVIEW, STATUS_APPROVED)
        );
        if (hasExisting) {
            throw ApiException.conflict("Bạn đã có hồ sơ đăng ký bán hàng đang chờ duyệt hoặc đã được phê duyệt.");
        }

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        SellerApplication app = new SellerApplication();
        app.setId(UUID.randomUUID().toString());
        app.setUserId(user.userId());
        app.setShopName(req.shopName().trim());
        app.setBusinessLicense(trimToNull(req.businessLicense()));
        app.setIdCardNumber(req.idCardNumber().trim());
        app.setTaxCode(trimToNull(req.taxCode()));
        app.setContactPhone(req.contactPhone().trim());
        app.setAddress(req.address().trim());
        app.setStatus(STATUS_UNDER_REVIEW);
        app.setCreatedAt(now);
        app.setUpdatedAt(now);

        SellerApplication saved = repository.save(app);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<SellerApplicationResponse> getMyApplications(String userId) {
        return repository.findByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<SellerApplicationResponse> listAll(String status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        Page<SellerApplication> result = (status == null || status.isBlank())
                ? repository.findByDeletedAtIsNullOrderByCreatedAtDesc(pageable)
                : repository.findByStatusAndDeletedAtIsNullOrderByCreatedAtDesc(status.trim().toUpperCase(), pageable);
        return result.map(this::toResponse);
    }

    public SellerApplicationResponse approve(String applicationId, AuthenticatedUser reviewer) {
        SellerApplication app = repository.findByIdAndDeletedAtIsNull(applicationId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy hồ sơ đăng ký bán hàng."));
        if (!STATUS_UNDER_REVIEW.equals(app.getStatus())) {
            throw ApiException.conflict("Hồ sơ này đã được xử lý trước đó.");
        }

        // D.2 B3: Grant SELLER role in auth-service FIRST before transitioning status to APPROVED.
        authIntegrationClient.grantSellerRole(app.getUserId());

        SellerApplication saved = transitionReviewStatus(
                applicationId,
                STATUS_APPROVED,
                null,
                reviewer.userId()
        );

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("applicationId", saved.getId());
        metadata.put("applicantUserId", saved.getUserId());
        metadata.put("decision", STATUS_APPROVED);
        auditEventPublisher.publish(
                "SellerApplicationReviewed",
                reviewer.userId(),
                firstRole(reviewer),
                "APPROVE_SELLER_APPLICATION",
                "SELLER_APPLICATION",
                saved.getId(),
                "SUCCESS",
                metadata
        );
        return toResponse(saved);
    }

    public SellerApplicationResponse reject(
            String applicationId,
            RejectSellerApplicationRequest req,
            AuthenticatedUser reviewer
    ) {
        SellerApplication app = repository.findByIdAndDeletedAtIsNull(applicationId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy hồ sơ đăng ký bán hàng."));
        if (!STATUS_UNDER_REVIEW.equals(app.getStatus())) {
            throw ApiException.conflict("Hồ sơ này đã được xử lý trước đó.");
        }

        SellerApplication saved = transitionReviewStatus(
                applicationId,
                STATUS_REJECTED,
                req.reason().trim(),
                reviewer.userId()
        );

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("applicationId", saved.getId());
        metadata.put("applicantUserId", saved.getUserId());
        metadata.put("decision", STATUS_REJECTED);
        metadata.put("reason", saved.getRejectionReason());
        auditEventPublisher.publish(
                "SellerApplicationReviewed",
                reviewer.userId(),
                firstRole(reviewer),
                "REJECT_SELLER_APPLICATION",
                "SELLER_APPLICATION",
                saved.getId(),
                "SUCCESS",
                metadata
        );
        return toResponse(saved);
    }

    private SellerApplication transitionReviewStatus(
            String applicationId,
            String targetStatus,
            String reason,
            String reviewerId
    ) {
        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        return txTemplate.execute(status -> {
            int updated = repository.reviewIfUnderReview(
                    applicationId,
                    targetStatus,
                    reason,
                    reviewerId,
                    now
            );
            if (updated == 0) {
                throw ApiException.conflict("Hồ sơ này đã được xử lý trước đó.");
            }
            return repository.findByIdAndDeletedAtIsNull(applicationId)
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy hồ sơ đăng ký bán hàng."));
        });
    }

    private SellerApplicationResponse toResponse(SellerApplication app) {
        return new SellerApplicationResponse(
                app.getId(),
                app.getUserId(),
                app.getShopName(),
                app.getBusinessLicense(),
                maskSensitive(app.getIdCardNumber()),
                maskSensitive(app.getTaxCode()),
                app.getContactPhone(),
                app.getAddress(),
                app.getStatus(),
                app.getRejectionReason(),
                app.getReviewedBy(),
                app.getReviewedAt(),
                app.getCreatedAt(),
                app.getUpdatedAt()
        );
    }

    private String maskSensitive(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() <= 4) {
            return "*".repeat(trimmed.length());
        }
        return "*".repeat(trimmed.length() - 4) + trimmed.substring(trimmed.length() - 4);
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String firstRole(AuthenticatedUser user) {
        if (user.roles() == null || user.roles().isEmpty()) {
            return "ADMIN";
        }
        return user.roles().get(0);
    }
}
