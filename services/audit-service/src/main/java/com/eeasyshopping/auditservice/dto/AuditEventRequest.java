package com.eeasyshopping.auditservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.Map;

public record AuditEventRequest(
        @NotBlank(message = "eventType không được để trống")
        @Size(max = 100, message = "eventType tối đa 100 ký tự")
        String eventType,

        @Size(max = 36, message = "actorId tối đa 36 ký tự")
        String actorId,

        @Size(max = 64, message = "actorRole tối đa 64 ký tự")
        String actorRole,

        @NotBlank(message = "action không được để trống")
        @Size(max = 100, message = "action tối đa 100 ký tự")
        String action,

        @NotBlank(message = "targetType không được để trống")
        @Size(max = 64, message = "targetType tối đa 64 ký tự")
        String targetType,

        @Size(max = 128, message = "targetId tối đa 128 ký tự")
        String targetId,

        @NotBlank(message = "result không được để trống")
        @Size(max = 32, message = "result tối đa 32 ký tự")
        String result,

        @Size(max = 128, message = "correlationId tối đa 128 ký tự")
        String correlationId,

        @NotBlank(message = "sourceService không được để trống")
        @Size(max = 64, message = "sourceService tối đa 64 ký tự")
        String sourceService,

        Map<String, Object> metadata,

        LocalDateTime occurredAt
) {
}
