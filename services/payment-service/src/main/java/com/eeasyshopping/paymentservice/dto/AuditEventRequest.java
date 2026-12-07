package com.eeasyshopping.paymentservice.dto;

import java.time.LocalDateTime;
import java.util.Map;

public record AuditEventRequest(
        String eventType,
        String actorId,
        String actorRole,
        String action,
        String targetType,
        String targetId,
        String result,
        String correlationId,
        String sourceService,
        Map<String, Object> metadata,
        LocalDateTime occurredAt
) {
}
