package com.eeasyshopping.notificationservice.dto;

import com.eeasyshopping.notificationservice.domain.NotificationDelivery;
import java.time.LocalDateTime;

public record NotificationDeliveryResponse(
        String id,
        String channel,
        String recipient,
        String status,
        String errorMessage,
        LocalDateTime sentAt
) {
    public static NotificationDeliveryResponse from(NotificationDelivery entity) {
        return new NotificationDeliveryResponse(
                entity.getId(),
                entity.getChannel(),
                entity.getRecipient(),
                entity.getStatus(),
                entity.getErrorMessage(),
                entity.getSentAt()
        );
    }
}
