package com.eeasyshopping.shopservice.service;

import com.eeasyshopping.shopservice.common.GlobalExceptionHandler;
import com.eeasyshopping.shopservice.dto.AuditEventPayload;
import com.eeasyshopping.shopservice.security.CorrelationIdFilter;
import com.eeasyshopping.shopservice.security.JwtAndServiceAuthFilter;
import java.time.LocalDateTime;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class AuditEventPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(AuditEventPublisher.class);
    private static final String SOURCE_SERVICE = "shop-service";

    private final RestClient restClient;
    private final String auditUrl;
    private final String serviceToken;
    private final String correlationHeader;

    public AuditEventPublisher(
            @Value("${app.services.audit-url:http://localhost:8087}") String auditUrl,
            @Value("${app.service-auth.token:}") String serviceToken,
            @Value("${app.correlation.header:X-Correlation-Id}") String correlationHeader
    ) {
        this.restClient = RestClient.builder().build();
        this.auditUrl = trimTrailingSlash(auditUrl);
        this.serviceToken = serviceToken;
        this.correlationHeader = correlationHeader;
    }

    public void publish(
            String eventType,
            String actorId,
            String actorRole,
            String action,
            String targetType,
            String targetId,
            String result,
            Map<String, Object> metadata
    ) {
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        AuditEventPayload payload = new AuditEventPayload(
                eventType,
                actorId,
                actorRole,
                action,
                targetType,
                targetId,
                result,
                correlationId,
                SOURCE_SERVICE,
                metadata,
                LocalDateTime.now(GlobalExceptionHandler.ZONE_VN)
        );
        try {
            RestClient.RequestBodySpec spec = restClient.post()
                    .uri(auditUrl + "/api/audit/events")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, serviceToken);
            if (correlationId != null && !correlationId.isBlank()) {
                spec.header(correlationHeader, correlationId);
            }
            spec.body(payload).retrieve().toBodilessEntity();
        } catch (Exception ex) {
            LOG.warn("Failed to publish audit event eventType={} targetId={}", eventType, targetId, ex);
        }
    }

    private String trimTrailingSlash(String value) {
        if (value == null) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
