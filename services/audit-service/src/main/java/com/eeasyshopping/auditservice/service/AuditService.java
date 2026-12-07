package com.eeasyshopping.auditservice.service;

import com.eeasyshopping.auditservice.domain.AuditLog;
import com.eeasyshopping.auditservice.dto.AuditEventRequest;
import com.eeasyshopping.auditservice.dto.AuditLogResponse;
import com.eeasyshopping.auditservice.repository.AuditLogRepository;
import com.eeasyshopping.auditservice.security.CorrelationIdFilter;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class AuditService {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "token", "accesstoken", "refreshtoken", "secret", "card", "cvv", "pin"
    );

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AuditLogResponse recordEvent(AuditEventRequest request) {
        String correlationId = request.correlationId();
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        }
        LocalDateTime occurredAt = request.occurredAt() != null
                ? request.occurredAt()
                : LocalDateTime.now(ZONE_VN);

        AuditLog logEntry = AuditLog.builder()
                .id(UUID.randomUUID().toString())
                .eventType(request.eventType())
                .actorId(request.actorId())
                .actorRole(request.actorRole())
                .action(request.action())
                .targetType(request.targetType())
                .targetId(request.targetId())
                .result(request.result())
                .correlationId(correlationId)
                .sourceService(request.sourceService())
                .metadataJson(serializeSanitizedMetadata(request.metadata()))
                .occurredAt(occurredAt)
                .build();

        return AuditLogResponse.from(auditLogRepository.save(logEntry));
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> searchLogs(
            String eventType,
            String actorId,
            String targetType,
            String targetId,
            String correlationId,
            String sourceService,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "occurredAt"));

        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (hasText(eventType)) {
                predicates.add(cb.equal(root.get("eventType"), eventType.trim()));
            }
            if (hasText(actorId)) {
                predicates.add(cb.equal(root.get("actorId"), actorId.trim()));
            }
            if (hasText(targetType)) {
                predicates.add(cb.equal(root.get("targetType"), targetType.trim()));
            }
            if (hasText(targetId)) {
                predicates.add(cb.equal(root.get("targetId"), targetId.trim()));
            }
            if (hasText(correlationId)) {
                predicates.add(cb.equal(root.get("correlationId"), correlationId.trim()));
            }
            if (hasText(sourceService)) {
                predicates.add(cb.equal(root.get("sourceService"), sourceService.trim()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return auditLogRepository.findAll(spec, pageable).map(AuditLogResponse::from);
    }

    private String serializeSanitizedMetadata(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return null;
        }
        Map<String, Object> sanitized = sanitizeMap(metadata);
        return objectMapper.writeValueAsString(sanitized);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> sanitizeMap(Map<String, Object> input) {
        Map<String, Object> clean = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            String key = entry.getKey();
            if (key == null) {
                continue;
            }
            String lower = key.toLowerCase(Locale.ROOT);
            if (isSensitiveKey(lower)) {
                clean.put(key, "***");
            } else if (entry.getValue() instanceof Map<?, ?> nested) {
                clean.put(key, sanitizeMap((Map<String, Object>) nested));
            } else {
                clean.put(key, entry.getValue());
            }
        }
        return clean;
    }

    private boolean isSensitiveKey(String lowerKey) {
        for (String sensitive : SENSITIVE_KEYS) {
            if (lowerKey.contains(sensitive)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
