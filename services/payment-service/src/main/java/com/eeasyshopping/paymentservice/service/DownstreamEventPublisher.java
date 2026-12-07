package com.eeasyshopping.paymentservice.service;

import com.eeasyshopping.paymentservice.common.ApiException;
import com.eeasyshopping.paymentservice.domain.Payment;
import com.eeasyshopping.paymentservice.domain.PaymentStatus;
import com.eeasyshopping.paymentservice.dto.AuditEventRequest;
import com.eeasyshopping.paymentservice.dto.NotificationEventRequest;
import com.eeasyshopping.paymentservice.dto.OrderPaymentResultEvent;
import com.eeasyshopping.paymentservice.security.CorrelationIdFilter;
import com.eeasyshopping.paymentservice.security.JwtAndServiceAuthFilter;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class DownstreamEventPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(DownstreamEventPublisher.class);
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final RestClient restClient;
    private final String orderServiceUrl;
    private final String notificationServiceUrl;
    private final String auditServiceUrl;
    private final String serviceAuthToken;
    private final String correlationHeader;

    public DownstreamEventPublisher(
            @Value("${app.services.order-url:http://localhost:8084}") String orderServiceUrl,
            @Value("${app.services.notification-url:http://localhost:8086}") String notificationServiceUrl,
            @Value("${app.services.audit-url:http://localhost:8087}") String auditServiceUrl,
            @Value("${app.service-auth.token:}") String serviceAuthToken,
            @Value("${app.correlation.header:X-Correlation-Id}") String correlationHeader
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.orderServiceUrl = stripTrailingSlash(orderServiceUrl);
        this.notificationServiceUrl = stripTrailingSlash(notificationServiceUrl);
        this.auditServiceUrl = stripTrailingSlash(auditServiceUrl);
        this.serviceAuthToken = serviceAuthToken;
        this.correlationHeader = correlationHeader;
    }

    public void publishPaymentInitiatedAudit(Payment payment) {
        String correlationId = resolveCorrelationId();
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("orderId", payment.getOrderId());
        metadata.put("providerCode", payment.getProviderCode());
        metadata.put("amount", payment.getAmount());
        metadata.put("status", payment.getStatus().name());

        AuditEventRequest auditEvent = new AuditEventRequest(
                "PaymentInitiated",
                payment.getUserId(),
                "CUSTOMER",
                "PAYMENT_INITIATED",
                "PAYMENT",
                payment.getId(),
                "SUCCESS",
                correlationId,
                "payment-service",
                metadata,
                LocalDateTime.now(ZONE_VN)
        );
        postEvent(auditServiceUrl + "/api/audit/events", auditEvent, correlationId, "audit-service");
    }

    public void publishPaymentResult(Payment payment) {
        String correlationId = resolveCorrelationId();
        String eventType = resolveEventType(payment.getStatus());

        OrderPaymentResultEvent orderEvent = new OrderPaymentResultEvent(
                payment.getOrderId(),
                payment.getId(),
                payment.getStatus().name(),
                payment.getAmount(),
                payment.getProviderRef(),
                eventType
        );
        ApiException orderDeliveryFailure = null;
        try {
            postRequiredEvent(
                    orderServiceUrl + "/api/orders/events/payment-result",
                    orderEvent,
                    correlationId,
                    "order-service"
            );
        } catch (ApiException ex) {
            orderDeliveryFailure = ex;
        }

        String title = payment.getStatus() == PaymentStatus.SUCCEEDED
                ? "Thanh toán thành công"
                : "Thanh toán thất bại";
        String content = payment.getStatus() == PaymentStatus.SUCCEEDED
                ? "Thanh toán thành công cho đơn hàng " + payment.getOrderId()
                : "Thanh toán thất bại cho đơn hàng " + payment.getOrderId();
        NotificationEventRequest notificationEvent = new NotificationEventRequest(
                eventType,
                payment.getUserId(),
                payment.getOrderId(),
                payment.getId(),
                payment.getStatus().name(),
                payment.getAmount(),
                payment.getProviderRef(),
                title,
                content
        );
        postEvent(
                notificationServiceUrl + "/api/notifications/events",
                notificationEvent,
                correlationId,
                "notification-service"
        );

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("orderId", payment.getOrderId());
        metadata.put("providerCode", payment.getProviderCode());
        metadata.put("status", payment.getStatus().name());
        if (payment.getProviderRef() != null) {
            metadata.put("providerRef", payment.getProviderRef());
        }
        AuditEventRequest auditEvent = new AuditEventRequest(
                eventType,
                payment.getUserId(),
                "SYSTEM",
                payment.getStatus() == PaymentStatus.SUCCEEDED ? "PAYMENT_SUCCEEDED" : "PAYMENT_FAILED",
                "PAYMENT",
                payment.getId(),
                payment.getStatus() == PaymentStatus.SUCCEEDED ? "SUCCESS" : "FAILED",
                correlationId,
                "payment-service",
                metadata,
                LocalDateTime.now(ZONE_VN)
        );
        postEvent(auditServiceUrl + "/api/audit/events", auditEvent, correlationId, "audit-service");
        if (orderDeliveryFailure != null) {
            throw orderDeliveryFailure;
        }
    }

    private void postRequiredEvent(String url, Object body, String correlationId, String targetService) {
        try {
            sendEvent(url, body, correlationId);
        } catch (Exception ex) {
            LOG.error("Failed to deliver required event to {} at {}: {}", targetService, url, ex.getMessage());
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "SERVICE_UNAVAILABLE",
                    "Không thể gửi kết quả thanh toán tới " + targetService + "."
            );
        }
    }

    private void postEvent(String url, Object body, String correlationId, String targetService) {
        try {
            sendEvent(url, body, correlationId);
        } catch (Exception ex) {
            LOG.warn("Failed to deliver event to {} at {}: {}", targetService, url, ex.getMessage());
        }
    }

    private void sendEvent(String url, Object body, String correlationId) {
        restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, serviceAuthToken)
                .header(correlationHeader, correlationId)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private String resolveEventType(PaymentStatus status) {
        if (status == PaymentStatus.SUCCEEDED) {
            return "PaymentSucceeded";
        }
        if (status == PaymentStatus.EXPIRED) {
            return "PaymentExpired";
        }
        return "PaymentFailed";
    }

    private String resolveCorrelationId() {
        String existing = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (existing != null && !existing.isBlank()) {
            return existing;
        }
        return UUID.randomUUID().toString();
    }

    private String stripTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
