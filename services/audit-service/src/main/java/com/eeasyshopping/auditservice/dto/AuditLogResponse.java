package com.eeasyshopping.auditservice.dto;

import com.eeasyshopping.auditservice.domain.AuditLog;
import java.time.LocalDateTime;

public record AuditLogResponse(
        String id,
        String eventType,
        String actorId,
        String actorRole,
        String action,
        String targetType,
        String targetId,
        String result,
        String correlationId,
        String sourceService,
        String metadataJson,
        LocalDateTime occurredAt
) {
    public static AuditLogResponse from(AuditLog entity) {
        return new AuditLogResponse(
                entity.getId(),
                entity.getEventType(),
                entity.getActorId(),
                entity.getActorRole(),
                entity.getAction(),
                entity.getTargetType(),
                entity.getTargetId(),
                entity.getResult(),
                entity.getCorrelationId(),
                entity.getSourceService(),
                entity.getMetadataJson(),
                entity.getOccurredAt()
        );
    }
}
