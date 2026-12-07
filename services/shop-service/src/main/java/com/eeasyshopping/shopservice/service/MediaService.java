package com.eeasyshopping.shopservice.service;

import com.eeasyshopping.shopservice.common.ApiException;
import com.eeasyshopping.shopservice.common.GlobalExceptionHandler;
import com.eeasyshopping.shopservice.domain.MediaFile;
import com.eeasyshopping.shopservice.dto.MediaUploadResponse;
import com.eeasyshopping.shopservice.repository.MediaFileRepository;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MediaService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp",
            "image/gif",
            "application/pdf"
    );

    private final MinioStorageService minioStorageService;
    private final MediaFileRepository mediaFileRepository;

    public MediaService(MinioStorageService minioStorageService, MediaFileRepository mediaFileRepository) {
        this.minioStorageService = minioStorageService;
        this.mediaFileRepository = mediaFileRepository;
    }

    @Transactional
    public MediaUploadResponse upload(String ownerId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Tệp tải lên không được để trống.");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw ApiException.badRequest("Định dạng tệp không được hỗ trợ.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw ApiException.badRequest("Không thể đọc nội dung tệp tải lên.");
        }

        String id = UUID.randomUUID().toString();
        String safeFileName = sanitizeFilename(file.getOriginalFilename());
        String objectKey = "media/" + ownerId + "/" + id + "_" + safeFileName;
        String url = minioStorageService.upload(objectKey, bytes, contentType);

        MediaFile entity = new MediaFile();
        entity.setId(id);
        entity.setOwnerId(ownerId);
        entity.setObjectKey(objectKey);
        entity.setUrl(url);
        entity.setContentType(contentType);
        entity.setSizeBytes(file.getSize());
        entity.setCreatedAt(LocalDateTime.now(GlobalExceptionHandler.ZONE_VN));
        mediaFileRepository.save(entity);

        return new MediaUploadResponse(entity.getId(), entity.getUrl(), entity.getContentType(), entity.getSizeBytes());
    }

    private String sanitizeFilename(String original) {
        if (original == null || original.isBlank()) {
            return "file";
        }
        String sanitized = original.replaceAll("[^a-zA-Z0-9._-]", "_");
        return sanitized.length() > 80 ? sanitized.substring(sanitized.length() - 80) : sanitized;
    }
}
