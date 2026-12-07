package com.eeasyshopping.shopservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eeasyshopping.shopservice.common.ApiException;
import com.eeasyshopping.shopservice.common.GlobalExceptionHandler;
import com.eeasyshopping.shopservice.domain.Inventory;
import com.eeasyshopping.shopservice.domain.InventoryReservation;
import com.eeasyshopping.shopservice.domain.SellerApplication;
import com.eeasyshopping.shopservice.repository.InventoryRepository;
import com.eeasyshopping.shopservice.repository.InventoryReservationRepository;
import com.eeasyshopping.shopservice.repository.SellerApplicationRepository;
import com.eeasyshopping.shopservice.security.JwtAndServiceAuthFilter;
import com.eeasyshopping.shopservice.service.AuditEventPublisher;
import com.eeasyshopping.shopservice.service.AuthIntegrationClient;
import com.eeasyshopping.shopservice.service.InventoryReservationService;
import com.eeasyshopping.shopservice.service.MinioStorageService;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ShopServiceApplicationTests {

    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();
    private static final String SERVICE_TOKEN = "test-service-token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SellerApplicationRepository sellerApplicationRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private InventoryReservationRepository reservationRepository;

    @Autowired
    private InventoryReservationService inventoryReservationService;

    @MockitoBean
    private AuthIntegrationClient authIntegrationClient;

    @MockitoBean
    private AuditEventPublisher auditEventPublisher;

    @MockitoBean
    private MinioStorageService minioStorageService;

    @DynamicPropertySource
    static void registerJwtPublicKey(DynamicPropertyRegistry registry) {
        String publicKeyBase64 = Base64.getEncoder().encodeToString(RSA_KEY_PAIR.getPublic().getEncoded());
        registry.add("app.jwt.public-key-base64", () -> publicKeyBase64);
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @BeforeEach
    void setupMocks() {
        reset(authIntegrationClient, auditEventPublisher, minioStorageService);
        doNothing().when(authIntegrationClient).grantSellerRole(anyString());
        doNothing().when(auditEventPublisher).publish(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyMap()
        );
        when(minioStorageService.upload(anyString(), any(byte[].class), anyString()))
                .thenReturn("http://localhost:9000/eeasyshopping-media/media/test/file.png");
    }

    @Test
    void contextLoads() {
    }

    @Test
    void sellerApplicationFlowEnforcesEmailVerifiedAndAuthApprovalOrder() throws Exception {
        String applicantId = UUID.randomUUID().toString();
        String adminId = UUID.randomUUID().toString();

        String unverifiedToken = signJwt(
                applicantId, "user1@example.com", false,
                List.of("CUSTOMER"), List.of("SELLER_APPLICATION_CREATE", "SELLER_APPLICATION_READ_SELF")
        );
        String verifiedToken = signJwt(
                applicantId, "user1@example.com", true,
                List.of("CUSTOMER"), List.of("SELLER_APPLICATION_CREATE", "SELLER_APPLICATION_READ_SELF")
        );
        String adminToken = signJwt(
                adminId, "admin@example.com", true,
                List.of("ADMIN"), List.of("SELLER_APPLICATION_READ_ALL", "SELLER_APPLICATION_REVIEW")
        );

        String applyPayload = """
                {
                  "shopName": "Tech Gear VN",
                  "businessLicense": "BL-2026-001",
                  "idCardNumber": "079099001234",
                  "taxCode": "0312345678",
                  "contactPhone": "0909123456",
                  "address": "123 Nguyen Hue, Q1, HCMC"
                }
                """;

        // Unverified email -> 403
        mockMvc.perform(post("/api/seller-applications")
                        .header("Authorization", "Bearer " + unverifiedToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        // Verified email -> 201 with masked sensitive fields
        MvcResult createResult = mockMvc.perform(post("/api/seller-applications")
                        .header("Authorization", "Bearer " + verifiedToken)
                        .header("X-Correlation-Id", "corr-app-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-Id", "corr-app-1"))
                .andExpect(jsonPath("$.status").value("UNDER_REVIEW"))
                .andExpect(jsonPath("$.idCardNumber").value("********1234"))
                .andExpect(jsonPath("$.taxCode").value("******5678"))
                .andReturn();

        String applicationId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .get("id").asString();

        // Duplicate UNDER_REVIEW -> 409
        mockMvc.perform(post("/api/seller-applications")
                        .header("Authorization", "Bearer " + verifiedToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Self & admin listing
        mockMvc.perform(get("/api/seller-applications/me")
                        .header("Authorization", "Bearer " + verifiedToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(applicationId));

        mockMvc.perform(get("/api/seller-applications")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].idCardNumber").value("********1234"));

        // Auth service fails -> 503 and status stays UNDER_REVIEW
        doThrow(ApiException.serviceUnavailable("Auth down"))
                .when(authIntegrationClient).grantSellerRole(applicantId);

        mockMvc.perform(post("/api/seller-applications/" + applicationId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("SERVICE_UNAVAILABLE"));

        SellerApplication afterFailedApprove = sellerApplicationRepository.findById(applicationId).orElseThrow();
        assertEquals("UNDER_REVIEW", afterFailedApprove.getStatus());

        // Auth service succeeds -> Auth called first, status becomes APPROVED, audit published
        reset(authIntegrationClient, auditEventPublisher);
        doNothing().when(authIntegrationClient).grantSellerRole(applicantId);

        mockMvc.perform(post("/api/seller-applications/" + applicationId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewedBy").value(adminId));

        InOrder order = inOrder(authIntegrationClient, auditEventPublisher);
        order.verify(authIntegrationClient).grantSellerRole(applicantId);
        order.verify(auditEventPublisher).publish(
                eq("SellerApplicationReviewed"),
                eq(adminId),
                eq("ADMIN"),
                eq("APPROVE_SELLER_APPLICATION"),
                eq("SELLER_APPLICATION"),
                eq(applicationId),
                eq("SUCCESS"),
                anyMap()
        );

        // Double approve -> 409 CONFLICT
        mockMvc.perform(post("/api/seller-applications/" + applicationId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Reject flow on another user's application
        String applicant2 = UUID.randomUUID().toString();
        String verifiedToken2 = signJwt(
                applicant2, "user2@example.com", true,
                List.of("CUSTOMER"), List.of("SELLER_APPLICATION_CREATE")
        );
        MvcResult createResult2 = mockMvc.perform(post("/api/seller-applications")
                        .header("Authorization", "Bearer " + verifiedToken2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload))
                .andExpect(status().isCreated())
                .andReturn();
        String appId2 = objectMapper.readTree(createResult2.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(post("/api/seller-applications/" + appId2 + "/reject")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Thiếu giấy phép kinh doanh hợp lệ\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Thiếu giấy phép kinh doanh hợp lệ"));

        // Double reject -> 409 CONFLICT
        mockMvc.perform(post("/api/seller-applications/" + appId2 + "/reject")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Thử từ chối lần 2\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test
    void shopProductSkuInventoryAndPublicCatalogCrudFlow() throws Exception {
        String sellerId = UUID.randomUUID().toString();
        String otherSellerId = UUID.randomUUID().toString();
        String adminId = UUID.randomUUID().toString();

        String sellerToken = signJwt(
                sellerId, "seller@example.com", true,
                List.of("SELLER"),
                List.of("SHOP_CREATE", "SHOP_READ_SELF", "SHOP_MANAGE_SELF",
                        "PRODUCT_MANAGE_SELF", "INVENTORY_MANAGE_SELF", "COLLECTION_MANAGE_SELF")
        );
        String otherSellerToken = signJwt(
                otherSellerId, "other@example.com", true,
                List.of("SELLER"),
                List.of("SHOP_MANAGE_SELF", "PRODUCT_MANAGE_SELF")
        );
        String adminToken = signJwt(
                adminId, "admin@example.com", true,
                List.of("ADMIN"),
                List.of("CATEGORY_MANAGE", "SHOP_MANAGE_ALL", "PRODUCT_MODERATE")
        );

        // Media upload
        MockMultipartFile file = new MockMultipartFile(
                "file", "logo.png", "image/png", "png-bytes".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/media/upload")
                        .file(file)
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.url").value("http://localhost:9000/eeasyshopping-media/media/test/file.png"))
                .andExpect(jsonPath("$.contentType").value("image/png"));

        // Category CRUD
        MvcResult catRes = mockMvc.perform(post("/api/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Electronics",
                                  "slug": "electronics-shop-test"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String categoryId = objectMapper.readTree(catRes.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(get("/api/public/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + categoryId + "')].slug").value("electronics-shop-test"));

        // Create shop
        MvcResult shopRes = mockMvc.perform(post("/api/shops")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Gadget Hub",
                                  "description": "Quality electronics",
                                  "address": "45 Le Loi, HCMC",
                                  "phone": "0901112233",
                                  "logoUrl": "http://localhost:9000/eeasyshopping-media/logo.png"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();
        String shopId = objectMapper.readTree(shopRes.getResponse().getContentAsString()).get("id").asString();

        // Duplicate shop for same owner -> 409
        mockMvc.perform(post("/api/shops")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Second Shop",
                                  "address": "45 Le Loi, HCMC",
                                  "phone": "0901112233"
                                }
                                """))
                .andExpect(status().isConflict());

        // Cross-owner PATCH -> 403
        mockMvc.perform(patch("/api/shops/" + shopId)
                        .header("Authorization", "Bearer " + otherSellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijacked\"}"))
                .andExpect(status().isForbidden());

        // Owner PATCH -> 200
        mockMvc.perform(patch("/api/shops/" + shopId)
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Gadget Hub Official\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Gadget Hub Official"));

        // Create product with inline SKU
        MvcResult prodRes = mockMvc.perform(post("/api/shops/" + shopId + "/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Mechanical Keyboard",
                                  "description": "Hot-swappable RGB keyboard",
                                  "categoryIds": ["%s"],
                                  "imageUrls": ["http://localhost:9000/eeasyshopping-media/kb1.png"],
                                  "skus": [
                                    {
                                      "skuCode": "KB-RED-01",
                                      "variantDescription": "Red Switch",
                                      "price": 1250000.00,
                                      "initialStock": 10
                                    }
                                  ]
                                }
                                """.formatted(categoryId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.skus[0].skuCode").value("KB-RED-01"))
                .andExpect(jsonPath("$.skus[0].availableStock").value(10))
                .andReturn();

        JsonNode prodNode = objectMapper.readTree(prodRes.getResponse().getContentAsString());
        String productId = prodNode.get("id").asString();
        String skuId = prodNode.get("skus").get(0).get("id").asString();

        // Update inventory
        mockMvc.perform(put("/api/skus/" + skuId + "/inventory")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stockQuantity\":15}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(15))
                .andExpect(jsonPath("$.availableStock").value(15));

        // Create collection & add product
        MvcResult colRes = mockMvc.perform(post("/api/shops/" + shopId + "/collections")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Best Sellers\",\"description\":\"Top picks\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String collectionId = objectMapper.readTree(colRes.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(post("/api/collections/" + collectionId + "/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"" + productId + "\",\"sortOrder\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].productId").value(productId));

        // Public endpoints
        mockMvc.perform(get("/api/public/shops/" + shopId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Gadget Hub Official"));

        mockMvc.perform(get("/api/public/shops/" + shopId + "/collections"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].items[0].productName").value("Mechanical Keyboard"));

        mockMvc.perform(get("/api/public/products")
                        .param("q", "Keyboard")
                        .param("categoryId", categoryId)
                        .param("shopId", shopId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(productId))
                .andExpect(jsonPath("$.content[0].skus[0].availableStock").value(15));

        // Moderate product -> hidden from public
        mockMvc.perform(patch("/api/products/" + productId + "/moderate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"MODERATED\",\"reason\":\"Policy review\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MODERATED"));

        mockMvc.perform(get("/api/public/products/" + productId))
                .andExpect(status().isNotFound());

        // Soft deletes
        mockMvc.perform(delete("/api/skus/" + skuId)
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/products/" + productId)
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/categories/" + categoryId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void batchGetAndAtomicReservationCommitReleaseAndInsufficientStock() throws Exception {
        String sellerId = UUID.randomUUID().toString();
        String sellerToken = signJwt(
                sellerId, "inv-seller@example.com", true,
                List.of("SELLER"),
                List.of("SHOP_CREATE", "PRODUCT_MANAGE_SELF", "INVENTORY_MANAGE_SELF")
        );

        MvcResult shopRes = mockMvc.perform(post("/api/shops")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Inventory Store",
                                  "address": "99 Tran Hung Dao",
                                  "phone": "0908887766"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String shopId = objectMapper.readTree(shopRes.getResponse().getContentAsString()).get("id").asString();

        MvcResult prodRes = mockMvc.perform(post("/api/shops/" + shopId + "/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Wireless Mouse",
                                  "skus": [
                                    {
                                      "skuCode": "MOUSE-BLK-01",
                                      "variantDescription": "Matte Black",
                                      "price": 450000.00,
                                      "initialStock": 10
                                    },
                                    {
                                      "skuCode": "MOUSE-INACTIVE-02",
                                      "variantDescription": "Disabled Variant",
                                      "price": 450000.00,
                                      "initialStock": 5,
                                      "status": "INACTIVE"
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode prodNode = objectMapper.readTree(prodRes.getResponse().getContentAsString());
        String activeSkuId = prodNode.get("skus").get(0).get("id").asString();
        String inactiveSkuId = prodNode.get("skus").get(1).get("id").asString();
        String missingSkuId = UUID.randomUUID().toString();

        // Batch-get returns entry for every requested SKU
        mockMvc.perform(post("/api/skus/batch-get")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skuIds": ["%s", "%s", "%s"]
                                }
                                """.formatted(activeSkuId, inactiveSkuId, missingSkuId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].exists").value(true))
                .andExpect(jsonPath("$.items[0].sellable").value(true))
                .andExpect(jsonPath("$.items[0].currentPrice").value(450000.00))
                .andExpect(jsonPath("$.items[0].shopName").value("Inventory Store"))
                .andExpect(jsonPath("$.items[1].exists").value(true))
                .andExpect(jsonPath("$.items[1].sellable").value(false))
                .andExpect(jsonPath("$.items[2].exists").value(false))
                .andExpect(jsonPath("$.items[2].sellable").value(false));

        // Reserve unsellable SKU -> 422
        mockMvc.perform(post("/api/inventory/reservations")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey": "idem-unsellable",
                                  "items": [{ "skuId": "%s", "quantity": 1 }]
                                }
                                """.formatted(inactiveSkuId)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("UNPROCESSABLE_ENTITY"));

        // Reserve qty 4 -> 200 ACTIVE
        String reservePayload = """
                {
                  "idempotencyKey": "idem-order-1",
                  "orderId": "%s",
                  "items": [{ "skuId": "%s", "quantity": 4 }]
                }
                """.formatted(UUID.randomUUID(), activeSkuId);

        mockMvc.perform(post("/api/inventory/reservations")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.items[0].skuCode").value("MOUSE-BLK-01"))
                .andExpect(jsonPath("$.items[0].productName").value("Wireless Mouse"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(450000.00))
                .andExpect(jsonPath("$.items[0].shopId").value(shopId));

        // Idempotent retry -> 200 without double-reserving
        mockMvc.perform(post("/api/inventory/reservations")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        Inventory afterReserve = inventoryRepository.findById(activeSkuId).orElseThrow();
        assertEquals(10, afterReserve.getStockQuantity());
        assertEquals(4, afterReserve.getReservedQuantity());

        // Setting stock below reservedQuantity -> 409 CONFLICT
        mockMvc.perform(put("/api/skus/" + activeSkuId + "/inventory")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stockQuantity\":3}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Insufficient stock (available=6, requested=7) -> 409 CONFLICT
        mockMvc.perform(post("/api/inventory/reservations")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey": "idem-order-over",
                                  "items": [{ "skuId": "%s", "quantity": 7 }]
                                }
                                """.formatted(activeSkuId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Commit -> 200 COMMITTED, idempotent on retry
        mockMvc.perform(post("/api/inventory/reservations/idem-order-1/commit")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMMITTED"));

        mockMvc.perform(post("/api/inventory/reservations/idem-order-1/commit")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMMITTED"));

        Inventory afterCommit = inventoryRepository.findById(activeSkuId).orElseThrow();
        assertEquals(6, afterCommit.getStockQuantity());
        assertEquals(0, afterCommit.getReservedQuantity());

        // Reserve 2 and release -> 200 RELEASED, idempotent on retry
        mockMvc.perform(post("/api/inventory/reservations")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey": "idem-order-2",
                                  "items": [{ "skuId": "%s", "quantity": 2 }]
                                }
                                """.formatted(activeSkuId)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/inventory/reservations/idem-order-2/release")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));

        mockMvc.perform(post("/api/inventory/reservations/idem-order-2/release")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));

        Inventory afterRelease = inventoryRepository.findById(activeSkuId).orElseThrow();
        assertEquals(6, afterRelease.getStockQuantity());
        assertEquals(0, afterRelease.getReservedQuantity());

        // Scheduled expiry test
        mockMvc.perform(post("/api/inventory/reservations")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey": "idem-order-expire",
                                  "items": [{ "skuId": "%s", "quantity": 2 }]
                                }
                                """.formatted(activeSkuId)))
                .andExpect(status().isOk());

        List<InventoryReservation> toExpire = reservationRepository
                .findByIdempotencyKeyOrderBySkuIdAsc("idem-order-expire");
        for (InventoryReservation res : toExpire) {
            res.setExpiresAt(LocalDateTime.now(GlobalExceptionHandler.ZONE_VN).minusMinutes(1));
        }
        reservationRepository.saveAll(toExpire);

        inventoryReservationService.expireStaleReservations();

        Inventory afterExpire = inventoryRepository.findById(activeSkuId).orElseThrow();
        assertEquals(0, afterExpire.getReservedQuantity());
        List<InventoryReservation> expiredRows = reservationRepository
                .findByIdempotencyKeyOrderBySkuIdAsc("idem-order-expire");
        assertEquals("EXPIRED", expiredRows.get(0).getStatus());

        // Commit on EXPIRED -> 409 CONFLICT
        mockMvc.perform(post("/api/inventory/reservations/idem-order-expire/commit")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Restock on EXPIRED -> 200 EXPIRED (idempotent, no stock added)
        mockMvc.perform(post("/api/inventory/reservations/idem-order-expire/restock")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXPIRED"));
        assertEquals(6, inventoryRepository.findById(activeSkuId).orElseThrow().getStockQuantity());

        // Restock on RELEASED -> 200 RELEASED (idempotent, no stock added)
        mockMvc.perform(post("/api/inventory/reservations/idem-order-2/restock")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));
        assertEquals(6, inventoryRepository.findById(activeSkuId).orElseThrow().getStockQuantity());

        // Restock on COMMITTED -> 200 RESTOCKED and stock restored (6 + 4 = 10)
        mockMvc.perform(post("/api/inventory/reservations/idem-order-1/restock")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESTOCKED"));
        Inventory afterRestock = inventoryRepository.findById(activeSkuId).orElseThrow();
        assertEquals(10, afterRestock.getStockQuantity());
        assertEquals(0, afterRestock.getReservedQuantity());

        // Retry restock on RESTOCKED -> 200 RESTOCKED (idempotent, stock remains 10)
        mockMvc.perform(post("/api/inventory/reservations/idem-order-1/restock")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESTOCKED"));
        assertEquals(10, inventoryRepository.findById(activeSkuId).orElseThrow().getStockQuantity());

        // Commit on RESTOCKED -> 409 CONFLICT
        mockMvc.perform(post("/api/inventory/reservations/idem-order-1/commit")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Customer JWT (even with ORDER_CREATE) gets 403 FORBIDDEN on reservation endpoints
        String customerToken = signJwt(
                UUID.randomUUID().toString(), "customer@example.com", true,
                List.of("CUSTOMER"), List.of("ORDER_CREATE")
        );
        mockMvc.perform(post("/api/inventory/reservations")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey": "idem-cust-forbidden",
                                  "items": [{ "skuId": "%s", "quantity": 1 }]
                                }
                                """.formatted(activeSkuId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        mockMvc.perform(post("/api/inventory/reservations/idem-order-1/restock")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));
    }

    private String signJwt(
            String userId,
            String email,
            boolean emailVerified,
            List<String> roles,
            List<String> permissions
    ) throws Exception {
        Map<String, Object> header = Map.of("alg", "RS256", "typ", "JWT");
        long now = Instant.now().getEpochSecond();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", userId);
        claims.put("iss", "eeasyshopping-auth");
        claims.put("iat", now);
        claims.put("exp", now + 3600);
        claims.put("jti", UUID.randomUUID().toString());
        claims.put("email", email);
        claims.put("emailVerified", emailVerified);
        claims.put("roles", roles);
        claims.put("permissions", permissions);

        Base64.Encoder urlEncoder = Base64.getUrlEncoder().withoutPadding();
        String headerEncoded = urlEncoder.encodeToString(
                objectMapper.writeValueAsString(header).getBytes(StandardCharsets.UTF_8)
        );
        String payloadEncoded = urlEncoder.encodeToString(
                objectMapper.writeValueAsString(claims).getBytes(StandardCharsets.UTF_8)
        );
        String signingInput = headerEncoded + "." + payloadEncoded;

        PrivateKey privateKey = RSA_KEY_PAIR.getPrivate();
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(privateKey);
        sig.update(signingInput.getBytes(StandardCharsets.UTF_8));
        String signatureEncoded = urlEncoder.encodeToString(sig.sign());

        return signingInput + "." + signatureEncoded;
    }
}
