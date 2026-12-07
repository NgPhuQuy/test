package com.eeasyshopping.authservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eeasyshopping.authservice.client.GoogleOAuthClient;
import com.eeasyshopping.authservice.common.ApiException;
import com.eeasyshopping.authservice.domain.User;
import com.eeasyshopping.authservice.dto.GoogleLoginRequest;
import com.eeasyshopping.authservice.repository.UserRepository;
import com.eeasyshopping.authservice.security.AuthenticatedUser;
import com.eeasyshopping.authservice.security.JwtAndServiceAuthFilter;
import com.eeasyshopping.authservice.security.JwtVerifier;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class AuthServiceApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtVerifier jwtVerifier;

    @Autowired
    private UserRepository userRepository;

    @Test
    void contextLoadsAndAdminSeeded() throws Exception {
        String loginPayload = """
                {
                  "email": "admin@eeasyshopping.local",
                  "password": "Admin@123456"
                }
                """;
        mockMvc.perform(post("/api/public/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("admin@eeasyshopping.local"))
                .andExpect(jsonPath("$.user.emailVerified").value(true))
                .andExpect(jsonPath("$.user.roles").isArray());
    }

    @Test
    void registerVerifyEmailLoginAndJwtClaims() throws Exception {
        String registerPayload = """
                {
                  "email": "alice@example.com",
                  "password": "Password123",
                  "fullName": "Alice Nguyen",
                  "phone": "0901234567"
                }
                """;

        MvcResult regResult = mockMvc.perform(post("/api/public/auth/register")
                        .header("X-Correlation-Id", "corr-reg-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-Id", "corr-reg-1"))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.emailVerified").value(false))
                .andExpect(jsonPath("$.verificationToken").isNotEmpty())
                .andReturn();

        JsonNode regNode = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String userId = regNode.get("userId").asString();
        String verificationToken = regNode.get("verificationToken").asString();

        User registeredUser = userRepository.findByIdAndDeletedAtIsNull(userId).orElseThrow();
        assertThat(registeredUser.getVerificationToken()).hasSize(64);
        assertThat(registeredUser.getVerificationToken()).isNotEqualTo(verificationToken);

        // Duplicate email -> 409 CONFLICT
        mockMvc.perform(post("/api/public/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Invalid verify token -> 400 INVALID
        mockMvc.perform(post("/api/public/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"invalid-token\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID"));

        // Valid verify token -> 200 OK
        mockMvc.perform(post("/api/public/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + verificationToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.userId").value(userId));

        // Wrong password -> 401 UNAUTHORIZED
        mockMvc.perform(post("/api/public/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@example.com\",\"password\":\"WrongPass123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        // Successful login -> 200 OK + RS256 JWT claims
        MvcResult loginResult = mockMvc.perform(post("/api/public/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@example.com\",\"password\":\"Password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.emailVerified").value(true))
                .andReturn();

        JsonNode loginNode = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginNode.get("accessToken").asString();

        Optional<AuthenticatedUser> verified = jwtVerifier.verify(accessToken);
        assertThat(verified).isPresent();
        assertThat(verified.get().userId()).isEqualTo(userId);
        assertThat(verified.get().email()).isEqualTo("alice@example.com");
        assertThat(verified.get().emailVerified()).isTrue();
        assertThat(verified.get().roles()).containsExactly("CUSTOMER");
        assertThat(verified.get().permissions()).contains("USER_READ_SELF", "ADDRESS_MANAGE_SELF", "ORDER_CREATE");

        // Decode JWT claims directly to verify iss, iat, exp, jti
        String[] parts = accessToken.split("\\.");
        Map<String, Object> claims = objectMapper.readValue(
                Base64.getUrlDecoder().decode(parts[1]),
                new TypeReference<>() {
                }
        );
        assertThat(claims.get("iss")).isEqualTo("eeasyshopping-auth");
        assertThat(claims.get("jti")).isNotNull();
        assertThat(((Number) claims.get("exp")).longValue())
                .isGreaterThan(((Number) claims.get("iat")).longValue());
    }

    @Test
    void refreshRotationLogoutAndPasswordReset() throws Exception {
        registerAndVerify("bob@example.com", "Password123", "Bob Tran");

        JsonNode loginNode = login("bob@example.com", "Password123");
        String accessToken = loginNode.get("accessToken").asString();
        String refreshToken1 = loginNode.get("refreshToken").asString();

        // Refresh token rotation
        MvcResult refreshResult = mockMvc.perform(post("/api/public/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken1 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        JsonNode refreshNode = objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        String refreshToken2 = refreshNode.get("refreshToken").asString();
        assertThat(refreshToken2).isNotEqualTo(refreshToken1);

        // Old refresh token is revoked -> 401
        mockMvc.perform(post("/api/public/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken1 + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        // Logout revokes current refresh token -> 204
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken2 + "\"}"))
                .andExpect(status().isNoContent());

        // Revoked refresh token fails -> 401
        mockMvc.perform(post("/api/public/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken2 + "\"}"))
                .andExpect(status().isUnauthorized());

        // Password reset request + confirm revokes sessions and updates password
        JsonNode activeLogin = login("bob@example.com", "Password123");
        String activeRefresh = activeLogin.get("refreshToken").asString();

        MvcResult resetReqResult = mockMvc.perform(post("/api/public/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bob@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message")
                        .value("Nếu email tồn tại, hướng dẫn đặt lại mật khẩu đã được gửi."))
                .andExpect(jsonPath("$.resetToken").isNotEmpty())
                .andReturn();

        String resetToken = objectMapper.readTree(resetReqResult.getResponse().getContentAsString())
                .get("resetToken").asString();

        User bob = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull("bob@example.com").orElseThrow();
        assertThat(bob.getPasswordResetToken()).hasSize(64);
        assertThat(bob.getPasswordResetToken()).isNotEqualTo(resetToken);

        mockMvc.perform(post("/api/public/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + resetToken + "\",\"newPassword\":\"NewPass1234\"}"))
                .andExpect(status().isOk());

        // Active refresh session was revoked on password reset
        mockMvc.perform(post("/api/public/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + activeRefresh + "\"}"))
                .andExpect(status().isUnauthorized());

        // Old password fails, new password succeeds
        mockMvc.perform(post("/api/public/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bob@example.com\",\"password\":\"Password123\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/public/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bob@example.com\",\"password\":\"NewPass1234\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void googleLoginCreatesVerifiedCustomer() throws Exception {
        String googlePayload = """
                {
                  "email": "googleuser@example.com",
                  "fullName": "Google User",
                  "googleSub": "google-sub-12345"
                }
                """;
        mockMvc.perform(post("/api/public/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(googlePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("googleuser@example.com"))
                .andExpect(jsonPath("$.user.emailVerified").value(true))
                .andExpect(jsonPath("$.user.roles[0]").value("CUSTOMER"));
    }

    @Test
    void googleLoginRejectsAutoLinkingAdminAccount() throws Exception {
        String adminGooglePayload = """
                {
                  "email": "admin@eeasyshopping.local",
                  "fullName": "Admin Google",
                  "googleSub": "google-sub-admin-attempt"
                }
                """;
        mockMvc.perform(post("/api/public/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adminGooglePayload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));
    }

    @Test
    void googleOnlineTokenInfoVerifiesIssAudAndEmailVerified() throws Exception {
        AtomicReference<String> responseJson = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/tokeninfo", exchange -> {
            byte[] body = responseJson.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        try {
            String tokenInfoUri = "http://localhost:" + server.getAddress().getPort() + "/tokeninfo";
            GoogleOAuthClient client = new GoogleOAuthClient(
                    objectMapper,
                    "expected-client-id",
                    "",
                    "",
                    "https://oauth2.googleapis.com/token",
                    tokenInfoUri,
                    false
            );
            GoogleLoginRequest req = new GoogleLoginRequest(null, "dummy-id-token", null, null, null);

            responseJson.set("""
                    {"aud":"expected-client-id","iss":"https://accounts.google.com","email_verified":"true","email":"Valid@Example.com","sub":"sub-1","name":"Valid User"}
                    """);
            GoogleOAuthClient.GoogleProfile profile = client.verifyAndExtract(req);
            assertThat(profile.googleSub()).isEqualTo("sub-1");
            assertThat(profile.email()).isEqualTo("valid@example.com");

            responseJson.set("""
                    {"aud":"expected-client-id","iss":"https://evil.example.com","email_verified":true,"email":"valid@example.com","sub":"sub-1"}
                    """);
            assertThatThrownBy(() -> client.verifyAndExtract(req))
                    .isInstanceOf(ApiException.class)
                    .extracting(ex -> ((ApiException) ex).getStatus())
                    .isEqualTo(HttpStatus.UNAUTHORIZED);

            responseJson.set("""
                    {"aud":"expected-client-id","iss":"accounts.google.com","email_verified":false,"email":"valid@example.com","sub":"sub-1"}
                    """);
            assertThatThrownBy(() -> client.verifyAndExtract(req))
                    .isInstanceOf(ApiException.class)
                    .extracting(ex -> ((ApiException) ex).getStatus())
                    .isEqualTo(HttpStatus.UNAUTHORIZED);

            responseJson.set("""
                    {"aud":"other-client-id","iss":"accounts.google.com","email_verified":true,"email":"valid@example.com","sub":"sub-1"}
                    """);
            assertThatThrownBy(() -> client.verifyAndExtract(req))
                    .isInstanceOf(ApiException.class)
                    .extracting(ex -> ((ApiException) ex).getStatus())
                    .isEqualTo(HttpStatus.UNAUTHORIZED);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void userProfileAndAddressCrudAndOwnershipRbac() throws Exception {
        String ownerId = registerAndVerify("charlie@example.com", "Password123", "Charlie Le");
        String ownerToken = login("charlie@example.com", "Password123").get("accessToken").asString();

        registerAndVerify("dave@example.com", "Password123", "Dave Pham");
        String otherToken = login("dave@example.com", "Password123").get("accessToken").asString();

        // Profile get & patch
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Charlie Le"));

        mockMvc.perform(patch("/api/users/me")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Charlie Updated\",\"phone\":\"0988777666\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Charlie Updated"))
                .andExpect(jsonPath("$.phone").value("0988777666"));

        // Create address
        String createAddress = """
                {
                  "recipientName": "Charlie Updated",
                  "phone": "0988777666",
                  "street": "123 Le Loi",
                  "ward": "Ben Nghe",
                  "district": "District 1",
                  "city": "Ho Chi Minh",
                  "isDefault": true
                }
                """;
        MvcResult addrResult = mockMvc.perform(post("/api/addresses")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createAddress))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andExpect(jsonPath("$.fullAddress").value("123 Le Loi, Ben Nghe, District 1, Ho Chi Minh"))
                .andReturn();

        String addressId = objectMapper.readTree(addrResult.getResponse().getContentAsString())
                .get("id").asString();

        // List & update address
        mockMvc.perform(get("/api/addresses")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(addressId));

        mockMvc.perform(patch("/api/addresses/" + addressId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"street\":\"456 Nguyen Hue\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullAddress").value("456 Nguyen Hue, Ben Nghe, District 1, Ho Chi Minh"));

        // Internal address lookup: unauthenticated -> 401
        mockMvc.perform(get("/api/users/" + ownerId + "/addresses/" + addressId))
                .andExpect(status().isUnauthorized());

        // Other user -> 403
        mockMvc.perform(get("/api/users/" + ownerId + "/addresses/" + addressId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());

        // Owner -> 200
        mockMvc.perform(get("/api/users/" + ownerId + "/addresses/" + addressId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(addressId));

        // Internal service token -> 200
        mockMvc.perform(get("/api/users/" + ownerId + "/addresses/" + addressId)
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(ownerId));

        // Soft delete -> 204, then internal lookup -> 404
        mockMvc.perform(delete("/api/addresses/" + addressId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/users/" + ownerId + "/addresses/" + addressId)
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void roleGrantUserStatusAndRbacEnforcement() throws Exception {
        String userId = registerAndVerify("eve@example.com", "Password123", "Eve Hoang");
        String customerToken = login("eve@example.com", "Password123").get("accessToken").asString();
        String adminToken = login("admin@eeasyshopping.local", "Admin@123456").get("accessToken").asString();

        // Unauthenticated -> 401
        mockMvc.perform(post("/api/users/" + userId + "/roles/SELLER"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        // Customer without USER_ROLE_GRANT -> 403
        mockMvc.perform(post("/api/users/" + userId + "/roles/SELLER")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        // Customer without ROLE_MANAGE -> 403
        mockMvc.perform(get("/api/roles")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // Admin grants SELLER idempotently -> 200
        mockMvc.perform(post("/api/users/" + userId + "/roles/SELLER")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.roles").isArray());

        // Internal service token can also grant SELLER idempotently -> 200
        MvcResult roleRes = mockMvc.perform(post("/api/users/" + userId + "/roles/SELLER")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, "test-service-token"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode roleNode = objectMapper.readTree(roleRes.getResponse().getContentAsString());
        List<String> roles = objectMapper.convertValue(roleNode.get("roles"), new TypeReference<>() {
        });
        assertThat(roles).containsExactly("CUSTOMER", "SELLER");

        // Admin lists roles & manages role permissions
        MvcResult rolesResult = mockMvc.perform(get("/api/roles")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rolesArray = objectMapper.readTree(rolesResult.getResponse().getContentAsString());
        String customerRoleId = null;
        String auditReadPermId = null;
        for (JsonNode r : rolesArray) {
            if ("CUSTOMER".equals(r.get("name").asString())) {
                customerRoleId = r.get("id").asString();
            }
            if ("ADMIN".equals(r.get("name").asString())) {
                for (JsonNode p : r.get("permissions")) {
                    if ("AUDIT_READ".equals(p.get("code").asString())) {
                        auditReadPermId = p.get("id").asString();
                    }
                }
            }
        }
        assertThat(customerRoleId).isNotNull();
        assertThat(auditReadPermId).isNotNull();

        mockMvc.perform(post("/api/roles/" + customerRoleId + "/permissions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissionId\":\"" + auditReadPermId + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/roles/" + customerRoleId + "/permissions/" + auditReadPermId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        // Admin suspends user -> user login fails with 403 FORBIDDEN
        mockMvc.perform(patch("/api/users/" + userId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));

        mockMvc.perform(post("/api/public/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"eve@example.com\",\"password\":\"Password123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));
    }

    private String registerAndVerify(String email, String password, String fullName) throws Exception {
        String payload = String.format(
                "{\"email\":\"%s\",\"password\":\"%s\",\"fullName\":\"%s\"}",
                email, password, fullName
        );
        MvcResult regResult = mockMvc.perform(post("/api/public/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode regNode = objectMapper.readTree(regResult.getResponse().getContentAsString(StandardCharsets.UTF_8));
        String verificationToken = regNode.get("verificationToken").asString();

        mockMvc.perform(post("/api/public/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + verificationToken + "\"}"))
                .andExpect(status().isOk());
        return regNode.get("userId").asString();
    }

    private JsonNode login(String email, String password) throws Exception {
        String payload = String.format("{\"email\":\"%s\",\"password\":\"%s\"}", email, password);
        MvcResult res = mockMvc.perform(post("/api/public/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Nested
    @SpringBootTest(properties = {
            "app.auth.expose-dev-tokens=false",
            "app.google.mock-enabled=false",
            "app.google.client-id="
    })
    @AutoConfigureMockMvc
    class HardenedDefaultsTests {

        @Autowired
        private MockMvc hardenedMockMvc;

        @Autowired
        private UserRepository hardenedUserRepository;

        @Test
        void registerAndResetHideTokensWhenExposeDevTokensIsFalse() throws Exception {
            String registerPayload = """
                    {
                      "email": "hidden-token@example.com",
                      "password": "Password123",
                      "fullName": "Hidden Token User"
                    }
                    """;

            hardenedMockMvc.perform(post("/api/public/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerPayload))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.email").value("hidden-token@example.com"))
                    .andExpect(jsonPath("$.verificationToken").doesNotExist());

            User user = hardenedUserRepository.findByEmailIgnoreCaseAndDeletedAtIsNull("hidden-token@example.com")
                    .orElseThrow();
            assertThat(user.getVerificationToken()).hasSize(64);

            hardenedMockMvc.perform(post("/api/public/auth/password-reset/request")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"hidden-token@example.com\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message")
                            .value("Nếu email tồn tại, hướng dẫn đặt lại mật khẩu đã được gửi."))
                    .andExpect(jsonPath("$.resetToken").doesNotExist());

            hardenedMockMvc.perform(post("/api/public/auth/password-reset/request")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"nonexistent@example.com\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message")
                            .value("Nếu email tồn tại, hướng dẫn đặt lại mật khẩu đã được gửi."))
                    .andExpect(jsonPath("$.resetToken").doesNotExist());
        }

        @Test
        void googleLoginRejectsUnconfiguredClientWhenMockDisabled() throws Exception {
            String googlePayload = """
                    {
                      "email": "unconfigured@example.com",
                      "fullName": "Unconfigured Google",
                      "googleSub": "google-sub-unconfigured"
                    }
                    """;

            hardenedMockMvc.perform(post("/api/public/auth/google")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(googlePayload))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.error").value("SERVICE_UNAVAILABLE"));
        }
    }
}
