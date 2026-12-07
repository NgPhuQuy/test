package com.eeasyshopping.paymentservice;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.eeasyshopping.paymentservice.common.ApiException;
import com.eeasyshopping.paymentservice.domain.Payment;
import com.eeasyshopping.paymentservice.domain.PaymentStatus;
import com.eeasyshopping.paymentservice.service.DownstreamEventPublisher;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class DownstreamEventPublisherTests {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void publishPaymentResultIncludesAmountAndToleratesNotificationAndAuditFailures() throws Exception {
        AtomicReference<String> orderBody = new AtomicReference<>();
        AtomicInteger notificationCalls = new AtomicInteger();
        AtomicInteger auditCalls = new AtomicInteger();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/orders/events/payment-result", exchange -> {
            byte[] bytes = exchange.getRequestBody().readAllBytes();
            orderBody.set(new String(bytes, StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.createContext("/api/notifications/events", exchange -> {
            notificationCalls.incrementAndGet();
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.createContext("/api/audit/events", exchange -> {
            auditCalls.incrementAndGet();
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        server.start();

        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            DownstreamEventPublisher publisher = new DownstreamEventPublisher(
                    baseUrl,
                    baseUrl,
                    baseUrl,
                    "svc-token",
                    "X-Correlation-Id"
            );

            Payment payment = samplePayment();
            assertDoesNotThrow(() -> publisher.publishPaymentResult(payment));

            JsonNode json = objectMapper.readTree(orderBody.get());
            assertEquals("ord-1", json.get("orderId").asString());
            assertEquals("pay-1", json.get("paymentId").asString());
            assertEquals("SUCCEEDED", json.get("status").asString());
            assertEquals(0, new BigDecimal("250000.00").compareTo(json.get("amount").decimalValue()));
            assertEquals("14000099", json.get("providerRef").asString());
            assertEquals("PaymentSucceeded", json.get("eventType").asString());
            assertEquals(1, notificationCalls.get());
            assertEquals(1, auditCalls.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void publishPaymentResultThrowsServiceUnavailableWhenOrderServiceReturns5xx() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/orders/events/payment-result", exchange -> {
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        server.createContext("/api/notifications/events", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.createContext("/api/audit/events", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();

        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            DownstreamEventPublisher publisher = new DownstreamEventPublisher(
                    baseUrl,
                    baseUrl,
                    baseUrl,
                    "svc-token",
                    "X-Correlation-Id"
            );

            ApiException ex = assertThrows(ApiException.class, () -> publisher.publishPaymentResult(samplePayment()));
            assertEquals(503, ex.getStatus().value());
            assertEquals("SERVICE_UNAVAILABLE", ex.getErrorCode());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void publishPaymentResultThrowsServiceUnavailableWhenOrderServiceUnreachable() throws IOException {
        int unusedPort;
        try (ServerSocket probe = new ServerSocket(0)) {
            unusedPort = probe.getLocalPort();
        }
        String closedUrl = "http://127.0.0.1:" + unusedPort;
        DownstreamEventPublisher publisher = new DownstreamEventPublisher(
                closedUrl,
                closedUrl,
                closedUrl,
                "svc-token",
                "X-Correlation-Id"
        );

        ApiException ex = assertThrows(ApiException.class, () -> publisher.publishPaymentResult(samplePayment()));
        assertEquals(503, ex.getStatus().value());
        assertEquals("SERVICE_UNAVAILABLE", ex.getErrorCode());
    }

    private Payment samplePayment() {
        return Payment.builder()
                .id("pay-1")
                .orderId("ord-1")
                .userId("user-1")
                .amount(new BigDecimal("250000.00"))
                .currency("VND")
                .providerCode("VNPAY")
                .status(PaymentStatus.SUCCEEDED)
                .idempotencyKey("idem-1")
                .txnRef("TXN123")
                .providerRef("14000099")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }
}
