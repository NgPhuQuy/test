package com.eeasyshopping.notificationservice.dto;

import com.eeasyshopping.notificationservice.domain.Notification;
import com.eeasyshopping.notificationservice.domain.NotificationDelivery;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import java.util.List;

public record NotificationResponse(
        String id,
        String userId,
        String eventType,
        String title,
        String content,
        @JsonProperty("isRead")
        boolean read,
        LocalDateTime readAt,
        LocalDateTime createdAt,
        List<NotificationDeliveryResponse> deliveries
) {
    public static NotificationResponse from(Notification entity, List<NotificationDelivery> deliveryEntities) {
        List<NotificationDeliveryResponse> mappedDeliveries = deliveryEntities == null
                ? List.of()
                : deliveryEntities.stream().map(NotificationDeliveryResponse::from).toList();
        return new NotificationResponse(
                entity.getId(),
                entity.getUserId(),
                entity.getEventType(),
                entity.getTitle(),
                entity.getContent(),
                entity.isRead(),
                entity.getReadAt(),
                entity.getCreatedAt(),
                mappedDeliveries
        );
    }
}
