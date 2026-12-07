package com.eeasyshopping.apigateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eeasyshopping.apigateway.security.CorrelationIdFilter;
import com.eeasyshopping.apigateway.security.HeaderSanitizerFilter;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ApiGatewayApplicationTests {

    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();
    private static final HttpServer DOWNSTREAM_STUB = startDownstreamStub();
    private static final AtomicReference<Headers> LAST_DOWNSTREAM_HEADERS = new AtomicReference<>();
    private static final AtomicReference<String> LAST_DOWNSTREAM_PATH = new AtomicReference<>();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        String publicKeyBase64 = Base64.getEncoder().encodeToString(RSA_KEY_PAIR.getPublic().getEncoded());
        String stubBaseUrl = "http://localhost:" + DOWNSTREAM_STUB.getAddress().getPort();
        registry.add("app.jwt.public-key-base64", () -> publicKeyBase64);
        registry.add("app.jwt.issuer", () -> "eeasyshopping-auth");
        registry.add("app.routes.auth-url", () -> stubBaseUrl);
        registry.add("app.routes.shop-url", () -> stubBaseUrl);
        registry.add("app.routes.cart-url", () -> stubBaseUrl);
        registry.add("app.routes.order-url", () -> stubBaseUrl);
        registry.add("app.routes.payment-url", () -> stubBaseUrl);
        registry.add("app.routes.notification-url", () -> stubBaseUrl);
        registry.add("app.routes.audit-url", () -> stubBaseUrl);
    }

    @AfterAll
    static void stopStubServer() {
        DOWNSTREAM_STUB.stop(0);
    }

    @BeforeEach
    void resetCapturedHeaders() {
        LAST_DOWNSTREAM_HEADERS.set(null);
        LAST_DOWNSTREAM_PATH.set(null);
    }

    @Test
    void contextLoads() {
    }

    @Test
    void actuatorHealthIsPermittedAndOtherActuatorPathsAreBlocked() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));
    }

    @Test
    void publicRoutesPassWithoutJwtAndReceiveCorrelationId() throws Exception {
        mockMvc.perform(get("/api/public/products")
                        .header("X-Correlation-Id", "corr-public-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", "corr-public-1"))
                .andExpect(jsonPath("$.ok").value(true));

        assertThat(LAST_DOWNSTREAM_PATH.get()).isEqualTo("/api/public/products");
        assertThat(LAST_DOWNSTREAM_HEADERS.get()).isNotNull();
        assertThat(LAST_DOWNSTREAM_HEADERS.get().getFirst("X-Correlation-Id")).isEqualTo("corr-public-1");
    }

    @Test
    void protectedRouteWithoutJwtReturns401ApiErrorResponse() throws Exception {
        mockMvc.perform(get("/api/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        assertThat(LAST_DOWNSTREAM_PATH.get()).isNull();
    }

    @Test
    void suspiciousPathsAreRejectedWith400Invalid() throws Exception {
        for (String path : List.of(
                "/api;x=1/cart",
                "/api/public/../cart",
                "/api//cart",
                "/api/public/%2e%2e/cart",
                "/api%5Ccart"
        )) {
            mockMvc.perform(get(URI.create("http://localhost" + path)))
                    .andExpect(status().isBadRequest())
                    .andExpect(header().exists("X-Correlation-Id"))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.error").value("INVALID"))
                    .andExpect(jsonPath("$.message").isNotEmpty())
                    .andExpect(jsonPath("$.timestamp").isNotEmpty());
        }

        assertThat(LAST_DOWNSTREAM_PATH.get()).isNull();
    }

    @Test
    void unknownPathWithoutJwtIsDeniedWith401() throws Exception {
        mockMvc.perform(get("/unknown/path"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        assertThat(LAST_DOWNSTREAM_PATH.get()).isNull();
    }

    @Test
    void inventoryInternalRouteIsNotExposedAtGateway() throws Exception {
        mockMvc.perform(get("/api/inventory/reserve"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        String validToken = createJwt(
                RSA_KEY_PAIR.getPrivate(),
                "eeasyshopping-auth",
                Instant.now().plusSeconds(300).getEpochSecond()
        );
        mockMvc.perform(get("/api/inventory/reserve")
                        .header("Authorization", "Bearer " + validToken))
                .andExpect(status().isNotFound());

        assertThat(LAST_DOWNSTREAM_PATH.get()).isNull();
    }

    @Test
    void protectedRouteWithExpiredOrInvalidJwtReturns401() throws Exception {
        String expiredToken = createJwt(
                RSA_KEY_PAIR.getPrivate(),
                "eeasyshopping-auth",
                Instant.now().minusSeconds(60).getEpochSecond()
        );

        mockMvc.perform(get("/api/cart")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/cart")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        assertThat(LAST_DOWNSTREAM_PATH.get()).isNull();
    }

    @Test
    void validRs256JwtPassesFilterAndStripsServiceTokenHeader() throws Exception {
        String validToken = createJwt(
                RSA_KEY_PAIR.getPrivate(),
                "eeasyshopping-auth",
                Instant.now().plusSeconds(300).getEpochSecond()
        );

        mockMvc.perform(get("/api/cart")
                        .header("Authorization", "Bearer " + validToken)
                        .header("X-Service-Token", "spoofed-internal-secret"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(jsonPath("$.ok").value(true));

        assertThat(LAST_DOWNSTREAM_PATH.get()).isEqualTo("/api/cart");
        Headers forwardedHeaders = LAST_DOWNSTREAM_HEADERS.get();
        assertThat(forwardedHeaders).isNotNull();
        assertThat(forwardedHeaders.getFirst("Authorization")).isEqualTo("Bearer " + validToken);
        assertThat(forwardedHeaders.keySet())
                .noneMatch(name -> HeaderSanitizerFilter.SERVICE_TOKEN_HEADER.equalsIgnoreCase(name));
    }

    @Test
    void corsPreflightAllowsConfiguredOriginAndExposesCorrelationHeader() throws Exception {
        mockMvc.perform(options("/api/cart")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Expose-Headers", "X-Correlation-Id"));
    }

    @Test
    void headerSanitizerAndCorrelationIdFiltersWrapRequestHeadersCorrectly() throws Exception {
        HeaderSanitizerFilter sanitizerFilter = new HeaderSanitizerFilter();
        CorrelationIdFilter correlationIdFilter = new CorrelationIdFilter("X-Correlation-Id");

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/cart");
        request.addHeader("x-service-token", "spoofed-value");
        request.addHeader("X-Custom-Header", "allowed");
        MockHttpServletResponse response = new MockHttpServletResponse();

        AtomicReference<HttpServletRequest> capturedRequest = new AtomicReference<>();
        MockFilterChain leafChain = new MockFilterChain() {
            @Override
            public void doFilter(
                    jakarta.servlet.ServletRequest req,
                    jakarta.servlet.ServletResponse res
            ) {
                capturedRequest.set((HttpServletRequest) req);
            }
        };

        correlationIdFilter.doFilter(request, response, (req, res) -> sanitizerFilter.doFilter(req, res, leafChain));

        HttpServletRequest wrapped = capturedRequest.get();
        assertThat(wrapped).isNotNull();
        assertThat(wrapped.getHeader("X-Service-Token")).isNull();
        assertThat(wrapped.getHeader("x-service-token")).isNull();
        assertThat(Collections.list(wrapped.getHeaders("X-Service-Token"))).isEmpty();
        assertThat(Collections.list(wrapped.getHeaderNames()))
                .noneMatch(name -> HeaderSanitizerFilter.SERVICE_TOKEN_HEADER.equalsIgnoreCase(name));
        assertThat(wrapped.getHeader("X-Custom-Header")).isEqualTo("allowed");

        String generatedCorrelationId = wrapped.getHeader("X-Correlation-Id");
        assertThat(generatedCorrelationId).isNotBlank();
        assertThat(Collections.list(wrapped.getHeaders("X-Correlation-Id"))).containsExactly(generatedCorrelationId);
        assertThat(Collections.list(wrapped.getHeaderNames())).contains("X-Correlation-Id");
        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo(generatedCorrelationId);
    }

    private String createJwt(PrivateKey privateKey, String issuer, long expEpochSeconds) throws Exception {
        Base64.Encoder urlEncoder = Base64.getUrlEncoder().withoutPadding();
        String headerJson = objectMapper.writeValueAsString(Map.of("alg", "RS256", "typ", "JWT"));
        String payloadJson = objectMapper.writeValueAsString(Map.of(
                "sub", "11111111-1111-1111-1111-111111111111",
                "iss", issuer,
                "iat", Instant.now().getEpochSecond(),
                "exp", expEpochSeconds,
                "email", "user@example.com",
                "emailVerified", true,
                "roles", List.of("CUSTOMER"),
                "permissions", List.of("CART_READ_SELF")
        ));
        String encodedHeader = urlEncoder.encodeToString(headerJson.getBytes(StandardCharsets.UTF_8));
        String encodedPayload = urlEncoder.encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
        String signingInput = encodedHeader + "." + encodedPayload;

        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(privateKey);
        signature.update(signingInput.getBytes(StandardCharsets.UTF_8));
        String encodedSig = urlEncoder.encodeToString(signature.sign());
        return signingInput + "." + encodedSig;
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate RSA test key pair", ex);
        }
    }

    private static HttpServer startDownstreamStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                Headers copy = new Headers();
                exchange.getRequestHeaders().forEach(copy::put);
                LAST_DOWNSTREAM_HEADERS.set(copy);
                LAST_DOWNSTREAM_PATH.set(exchange.getRequestURI().getPath());

                byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to start downstream stub server", ex);
        }
    }
}
