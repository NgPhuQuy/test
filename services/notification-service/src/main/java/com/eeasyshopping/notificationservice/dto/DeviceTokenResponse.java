package com.eeasyshopping.notificationservice.dto;

import com.eeasyshopping.notificationservice.domain.DeviceToken;
import java.time.LocalDateTime;

public record DeviceTokenResponse(
        String id,
        String userId,
        String token,
        String platform,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static DeviceTokenResponse from(DeviceToken entity) {
        return new DeviceTokenResponse(
                entity.getId(),
                entity.getUserId(),
                entity.getToken(),
                entity.getPlatform(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
