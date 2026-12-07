package com.eeasyshopping.authservice.client;

import com.eeasyshopping.authservice.security.CorrelationIdFilter;
import com.eeasyshopping.authservice.security.JwtAndServiceAuthFilter;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class AuditEventClient {

    private static final Logger LOG = LoggerFactory.getLogger(AuditEventClient.class);
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final RestClient restClient;
    private final String serviceToken;
    private final String correlationHeader;

    public AuditEventClient(
            @Value("${app.services.audit-url:http://localhost:8087}") String auditUrl,
            @Value("${app.service-auth.token:}") String serviceToken,
            @Value("${app.correlation.header:X-Correlation-Id}") String correlationHeader
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.restClient = RestClient.builder()
                .baseUrl(auditUrl)
                .requestFactory(factory)
                .build();
        this.serviceToken = serviceToken;
        this.correlationHeader = correlationHeader;
    }

    public void emit(
            String eventType,
            String actorId,
            String actorRole,
            String action,
            String targetType,
            String targetId,
            String result,
            Map<String, Object> metadata
    ) {
        try {
            String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("eventType", eventType);
            payload.put("actorId", actorId);
            payload.put("actorRole", actorRole);
            payload.put("action", action);
            payload.put("targetType", targetType);
            payload.put("targetId", targetId);
            payload.put("result", result);
            payload.put("correlationId", correlationId);
            payload.put("sourceService", "auth-service");
            payload.put("metadata", metadata);
            payload.put("occurredAt", LocalDateTime.now(ZONE_VN));

            RestClient.RequestBodySpec spec = restClient.post()
                    .uri("/api/audit/events")
                    .contentType(MediaType.APPLICATION_JSON);
            if (serviceToken != null && !serviceToken.isBlank()) {
                spec.header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, serviceToken);
            }
            if (correlationId != null && !correlationId.isBlank()) {
                spec.header(correlationHeader, correlationId);
            }
            spec.body(payload).retrieve().toBodilessEntity();
        } catch (Exception ex) {
            LOG.warn("Best-effort audit event '{}' failed: {}", eventType, ex.getMessage());
        }
    }
}
