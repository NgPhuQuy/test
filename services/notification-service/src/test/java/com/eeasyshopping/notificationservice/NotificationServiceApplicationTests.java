package com.eeasyshopping.notificationservice;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eeasyshopping.notificationservice.domain.DeviceToken;
import com.eeasyshopping.notificationservice.domain.Notification;
import com.eeasyshopping.notificationservice.dto.DeviceTokenResponse;
import com.eeasyshopping.notificationservice.repository.DeviceTokenRepository;
import com.eeasyshopping.notificationservice.repository.NotificationDeliveryRepository;
import com.eeasyshopping.notificationservice.repository.NotificationRepository;
import com.eeasyshopping.notificationservice.security.AuthenticatedUser;
import com.eeasyshopping.notificationservice.security.JwtAndServiceAuthFilter;
import com.eeasyshopping.notificationservice.security.JwtVerifier;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class NotificationServiceApplicationTests {

    private static final String USER_A = "11111111-1111-1111-1111-111111111111";
    private static final String USER_B = "22222222-2222-2222-2222-222222222222";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationDeliveryRepository deliveryRepository;

    @Autowired
    private DeviceTokenRepository deviceTokenRepository;

    @BeforeEach
    void cleanDatabase() {
        deliveryRepository.deleteAll();
        notificationRepository.deleteAll();
        deviceTokenRepository.deleteAll();
    }

    @Test
    void contextLoads() {
    }

    @Test
    void ingestEventAuthAndDeliveryStatusRules() throws Exception {
        String payload = """
                {
                  "userId": "11111111-1111-1111-1111-111111111111",
                  "email": "buyer@example.com",
                  "eventType": "ORDER_CREATED",
                  "title": "Đơn hàng đã được tạo",
                  "content": "Đơn hàng #1001 đã được tạo thành công.",
                  "metadata": {
                    "orderId": "ord-1001"
                  }
                }
                """;

        mockMvc.perform(post("/api/notifications/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/notifications/events")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "wrong-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/notifications/events")
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_READ_SELF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        mockMvc.perform(post("/api/notifications/events")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token")
                        .header("X-Correlation-Id", "corr-noti-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(header().string("X-Correlation-Id", "corr-noti-1"))
                .andExpect(jsonPath("$.userId").value(USER_A))
                .andExpect(jsonPath("$.eventType").value("ORDER_CREATED"))
                .andExpect(jsonPath("$.isRead").value(false))
                .andExpect(jsonPath("$.deliveries", hasSize(3)))
                .andExpect(jsonPath("$.deliveries[*].channel", containsInAnyOrder("IN_APP", "EMAIL", "FCM")))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='IN_APP')].status").value("SENT"))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='EMAIL')].status").value("SKIPPED"))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='FCM')].status").value("SKIPPED"));

        assertEquals(1, notificationRepository.count());
        assertEquals(3, deliveryRepository.count());
    }

    @Test
    void userNotificationsOrderedDescAndMarkReadIsolation() throws Exception {
        LocalDateTime olderTime = LocalDateTime.of(2026, 12, 1, 9, 0, 0);
        LocalDateTime newerTime = LocalDateTime.of(2026, 12, 1, 10, 0, 0);

        Notification older = notificationRepository.save(Notification.builder()
                .id(UUID.randomUUID().toString())
                .userId(USER_A)
                .eventType("ORDER_CREATED")
                .title("Older")
                .content("First notification")
                .read(false)
                .createdAt(olderTime)
                .build());

        Notification newer = notificationRepository.save(Notification.builder()
                .id(UUID.randomUUID().toString())
                .userId(USER_A)
                .eventType("ORDER_PAID")
                .title("Newer")
                .content("Second notification")
                .read(false)
                .createdAt(newerTime)
                .build());

        Notification otherUserNoti = notificationRepository.save(Notification.builder()
                .id(UUID.randomUUID().toString())
                .userId(USER_B)
                .eventType("ORDER_PAID")
                .title("Other user")
                .content("Hidden from user A")
                .read(false)
                .createdAt(newerTime.plusMinutes(5))
                .build());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/notifications")
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("CART_READ_SELF"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        mockMvc.perform(get("/api/notifications")
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_READ_SELF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(newer.getId()))
                .andExpect(jsonPath("$[1].id").value(older.getId()));

        mockMvc.perform(patch("/api/notifications/{id}/read", newer.getId())
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_READ_SELF"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        mockMvc.perform(patch("/api/notifications/{id}/read", newer.getId())
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_MANAGE_SELF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(newer.getId()))
                .andExpect(jsonPath("$.isRead").value(true))
                .andExpect(jsonPath("$.readAt").isNotEmpty());

        mockMvc.perform(patch("/api/notifications/{id}/read", otherUserNoti.getId())
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_MANAGE_SELF"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mockMvc.perform(patch("/api/notifications/{id}/read", UUID.randomUUID().toString())
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_MANAGE_SELF"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void deviceTokenCreateReactivateAndSoftDelete() throws Exception {
        String createBody = """
                {
                  "token": "fcm-device-token-abc",
                  "platform": "ANDROID"
                }
                """;

        mockMvc.perform(post("/api/notifications/device-tokens")
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_READ_SELF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        MvcResult createResult = mockMvc.perform(post("/api/notifications/device-tokens")
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_MANAGE_SELF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(USER_A))
                .andExpect(jsonPath("$.token").value("fcm-device-token-abc"))
                .andExpect(jsonPath("$.platform").value("ANDROID"))
                .andReturn();

        DeviceTokenResponse createdResponse = objectMapper.readValue(
                createResult.getResponse().getContentAsString(),
                DeviceTokenResponse.class
        );
        String tokenId = createdResponse.id();

        mockMvc.perform(delete("/api/notifications/device-tokens/{id}", tokenId)
                        .with(user(USER_B).authorities(new SimpleGrantedAuthority("NOTIFICATION_MANAGE_SELF"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mockMvc.perform(delete("/api/notifications/device-tokens/{id}", tokenId)
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_MANAGE_SELF"))))
                .andExpect(status().isNoContent());

        DeviceToken softDeleted = deviceTokenRepository.findById(tokenId).orElseThrow();
        assertNotNull(softDeleted.getDeletedAt());

        mockMvc.perform(delete("/api/notifications/device-tokens/{id}", tokenId)
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_MANAGE_SELF"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        String reactivateBody = """
                {
                  "token": "fcm-device-token-abc",
                  "platform": "IOS"
                }
                """;

        mockMvc.perform(post("/api/notifications/device-tokens")
                        .with(user(USER_A).authorities(new SimpleGrantedAuthority("NOTIFICATION_MANAGE_SELF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactivateBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(tokenId))
                .andExpect(jsonPath("$.platform").value("IOS"));

        DeviceToken reactivated = deviceTokenRepository.findById(tokenId).orElseThrow();
        assertNull(reactivated.getDeletedAt());
        assertEquals("IOS", reactivated.getPlatform());
    }

    @Test
    void jwtFilterVerifiesRs256AndStripsSystemEventIngestAuthority() throws Exception {
        KeyPairGenerator keyPairGen = KeyPairGenerator.getInstance("RSA");
        keyPairGen.initialize(2048);
        KeyPair keyPair = keyPairGen.generateKeyPair();
        String publicKeyBase64 = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());

        String headerJson = objectMapper.writeValueAsString(Map.of("alg", "RS256", "typ", "JWT"));
        String claimsJson = objectMapper.writeValueAsString(Map.of(
                "sub", USER_A,
                "iss", "eeasyshopping-auth",
                "exp", Instant.now().plusSeconds(300).getEpochSecond(),
                "email", "buyer@example.com",
                "emailVerified", true,
                "roles", List.of("CUSTOMER", JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST),
                "permissions", List.of("NOTIFICATION_READ_SELF", JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST)
        ));
        Base64.Encoder urlEncoder = Base64.getUrlEncoder().withoutPadding();
        String signingInput = urlEncoder.encodeToString(headerJson.getBytes(StandardCharsets.UTF_8))
                + "."
                + urlEncoder.encodeToString(claimsJson.getBytes(StandardCharsets.UTF_8));
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(keyPair.getPrivate());
        signature.update(signingInput.getBytes(StandardCharsets.UTF_8));
        String jwt = signingInput + "." + urlEncoder.encodeToString(signature.sign());

        JwtVerifier verifier = new JwtVerifier(objectMapper, publicKeyBase64, "eeasyshopping-auth");
        JwtAndServiceAuthFilter filter = new JwtAndServiceAuthFilter(verifier, "test-service-token");

        try {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/notifications");
            request.addHeader("Authorization", "Bearer " + jwt);
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());

            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            assertNotNull(auth);
            AuthenticatedUser principal = (AuthenticatedUser) auth.getPrincipal();
            assertEquals(USER_A, principal.userId());
            boolean hasIngestAuthority = auth.getAuthorities().stream()
                    .anyMatch(a -> JwtAndServiceAuthFilter.SYSTEM_EVENT_INGEST.equals(a.getAuthority()));
            assertEquals(false, hasIngestAuthority);
            boolean hasReadSelf = auth.getAuthorities().stream()
                    .anyMatch(a -> "NOTIFICATION_READ_SELF".equals(a.getAuthority()));
            assertEquals(true, hasReadSelf);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
