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
public class NotificationEventClient {

    private static final Logger LOG = LoggerFactory.getLogger(NotificationEventClient.class);
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final RestClient restClient;
    private final String serviceToken;
    private final String correlationHeader;

    public NotificationEventClient(
            @Value("${app.services.notification-url:http://localhost:8086}") String notificationUrl,
            @Value("${app.service-auth.token:}") String serviceToken,
            @Value("${app.correlation.header:X-Correlation-Id}") String correlationHeader
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.restClient = RestClient.builder()
                .baseUrl(notificationUrl)
                .requestFactory(factory)
                .build();
        this.serviceToken = serviceToken;
        this.correlationHeader = correlationHeader;
    }

    public void emitPasswordResetRequested(String userId, String email, String fullName) {
        try {
            String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("fullName", fullName);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("eventType", "PasswordResetRequested");
            payload.put("userId", userId);
            payload.put("email", email);
            payload.put("title", "Yêu cầu đặt lại mật khẩu");
            payload.put("content", "Chúng tôi đã nhận được yêu cầu đặt lại mật khẩu cho tài khoản của bạn.");
            payload.put("sourceService", "auth-service");
            payload.put("correlationId", correlationId);
            payload.put("metadata", data);
            payload.put("occurredAt", LocalDateTime.now(ZONE_VN));

            RestClient.RequestBodySpec spec = restClient.post()
                    .uri("/api/notifications/events")
                    .contentType(MediaType.APPLICATION_JSON);
            if (serviceToken != null && !serviceToken.isBlank()) {
                spec.header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, serviceToken);
            }
            if (correlationId != null && !correlationId.isBlank()) {
                spec.header(correlationHeader, correlationId);
            }
            spec.body(payload).retrieve().toBodilessEntity();
        } catch (Exception ex) {
            LOG.warn("Best-effort notification event 'PasswordResetRequested' failed: {}", ex.getMessage());
        }
    }
}
