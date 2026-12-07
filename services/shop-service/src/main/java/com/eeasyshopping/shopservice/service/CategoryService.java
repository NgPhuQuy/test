package com.eeasyshopping.shopservice.service;

import com.eeasyshopping.shopservice.common.ApiException;
import com.eeasyshopping.shopservice.common.GlobalExceptionHandler;
import com.eeasyshopping.shopservice.domain.Category;
import com.eeasyshopping.shopservice.dto.CategoryResponse;
import com.eeasyshopping.shopservice.dto.CreateCategoryRequest;
import com.eeasyshopping.shopservice.dto.UpdateCategoryRequest;
import com.eeasyshopping.shopservice.repository.CategoryRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_INACTIVE = "INACTIVE";
    private static final Set<String> VALID_STATUSES = Set.of(STATUS_ACTIVE, STATUS_INACTIVE);

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional
    public CategoryResponse create(CreateCategoryRequest req) {
        String slug = req.slug().trim().toLowerCase();
        if (categoryRepository.existsBySlug(slug)) {
            throw ApiException.conflict("Slug danh mục đã tồn tại.");
        }
        String parentId = trimToNull(req.parentId());
        if (parentId != null) {
            categoryRepository.findByIdAndDeletedAtIsNull(parentId)
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục cha."));
        }
        String status = normalizeStatus(req.status(), STATUS_ACTIVE);

        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        Category category = new Category();
        category.setId(UUID.randomUUID().toString());
        category.setName(req.name().trim());
        category.setSlug(slug);
        category.setParentId(parentId);
        category.setStatus(status);
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        return toResponse(categoryRepository.save(category));
    }

    @Transactional
    public CategoryResponse update(String id, UpdateCategoryRequest req) {
        Category category = categoryRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục."));
        if (req.name() != null && !req.name().isBlank()) {
            category.setName(req.name().trim());
        }
        if (req.slug() != null && !req.slug().isBlank()) {
            String slug = req.slug().trim().toLowerCase();
            if (categoryRepository.existsBySlugAndIdNot(slug, id)) {
                throw ApiException.conflict("Slug danh mục đã tồn tại.");
            }
            category.setSlug(slug);
        }
        if (req.parentId() != null) {
            String parentId = trimToNull(req.parentId());
            if (id.equals(parentId)) {
                throw ApiException.badRequest("Danh mục không thể tự làm danh mục cha của chính mình.");
            }
            if (parentId != null) {
                categoryRepository.findByIdAndDeletedAtIsNull(parentId)
                        .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục cha."));
            }
            category.setParentId(parentId);
        }
        if (req.status() != null && !req.status().isBlank()) {
            category.setStatus(normalizeStatus(req.status(), category.getStatus()));
        }
        category.setUpdatedAt(LocalDateTime.now(GlobalExceptionHandler.ZONE_VN));
        return toResponse(categoryRepository.save(category));
    }

    @Transactional
    public void delete(String id) {
        Category category = categoryRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục."));
        LocalDateTime now = LocalDateTime.now(GlobalExceptionHandler.ZONE_VN);
        category.setDeletedAt(now);
        category.setStatus(STATUS_INACTIVE);
        category.setUpdatedAt(now);
        categoryRepository.save(category);
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listPublicCategories() {
        return categoryRepository.findByStatusAndDeletedAtIsNullOrderByNameAsc(STATUS_ACTIVE).stream()
                .map(this::toResponse)
                .toList();
    }

    private String normalizeStatus(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String normalized = raw.trim().toUpperCase();
        if (!VALID_STATUSES.contains(normalized)) {
            throw ApiException.badRequest("Trạng thái danh mục không hợp lệ.");
        }
        return normalized;
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private CategoryResponse toResponse(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getSlug(),
                category.getParentId(),
                category.getStatus(),
                category.getCreatedAt(),
                category.getUpdatedAt()
        );
    }
}
