package com.eeasyshopping.cartservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eeasyshopping.cartservice.client.ShopClient;
import com.eeasyshopping.cartservice.client.ShopSkuInfo;
import com.eeasyshopping.cartservice.domain.CartItem;
import com.eeasyshopping.cartservice.domain.SkuVerificationStatus;
import com.eeasyshopping.cartservice.repository.CartItemRepository;
import com.eeasyshopping.cartservice.repository.CartRepository;
import com.eeasyshopping.cartservice.repository.ProcessedOrderEventRepository;
import com.eeasyshopping.cartservice.security.JwtAndServiceAuthFilter;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.UserRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class CartServiceApplicationTests {

    private static final String SERVICE_TOKEN = "test-service-token";
    private static final String USER_A = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    private static final String USER_B = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb";
    private static final String SKU_1 = "11111111-1111-1111-1111-111111111111";
    private static final String SKU_2 = "22222222-2222-2222-2222-222222222222";
    private static final String SKU_3 = "33333333-3333-3333-3333-333333333333";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private ProcessedOrderEventRepository processedOrderEventRepository;

    @MockitoBean
    private ShopClient shopClient;

    @BeforeEach
    void setUp() {
        cartItemRepository.deleteAll();
        cartRepository.deleteAll();
        processedOrderEventRepository.deleteAll();
        mockAllSkusSellable(new BigDecimal("150000.00"));
    }

    private void mockAllSkusSellable(BigDecimal price) {
        doAnswer(invocation -> {
            Collection<String> ids = invocation.getArgument(0);
            Map<String, ShopSkuInfo> map = new LinkedHashMap<>();
            for (String id : ids) {
                map.put(id, new ShopSkuInfo(id, SkuVerificationStatus.CONFIRMED_SELLABLE, price));
            }
            return map;
        }).when(shopClient).batchGetSkus(anyCollection());
    }

    private UserRequestPostProcessor customerUser(String userId) {
        return user(userId).authorities(
                new SimpleGrantedAuthority("CART_READ_SELF"),
                new SimpleGrantedAuthority("CART_MANAGE_SELF")
        );
    }

    @Test
    void contextLoads() {
    }

    @Test
    void scenario01LazyGetCartReturnsNullCartIdAndWritesNothingToDb() throws Exception {
        mockMvc.perform(get("/api/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/cart")
                        .with(customerUser(USER_A))
                        .header("X-Correlation-Id", "corr-get-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", "corr-get-1"))
                .andExpect(jsonPath("$.cartId").isEmpty())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items").isEmpty());

        assertThat(cartRepository.count()).isZero();
        assertThat(cartItemRepository.count()).isZero();
    }

    @Test
    void scenario02PostCreatesCartMergesDuplicateSkuAndHandlesConcurrentPostsSafely() throws Exception {
        String addTwo = """
                { "skuId": "%s", "quantity": 2 }
                """.formatted(SKU_1);

        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addTwo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cartId").isNotEmpty())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].skuId").value(SKU_1))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].version").value(0))
                .andExpect(jsonPath("$.items[0].availabilityStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$.items[0].priceUnavailable").value(false))
                .andExpect(jsonPath("$.items[0].estimatedUnitPrice").value(150000.0));

        String addThree = """
                { "skuId": "%s", "quantity": 3 }
                """.formatted(SKU_1);

        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addThree))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(5))
                .andExpect(jsonPath("$.items[0].version").value(1));

        // Concurrent POSTs for a fresh user (USER_B) adding the same SKU simultaneously
        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.countDown();
                start.await();
                MvcResult res = mockMvc.perform(post("/api/cart/items")
                                .with(customerUser(USER_B))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(addTwo))
                        .andReturn();
                return res.getResponse().getStatus();
            });
        }
        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> task : tasks) {
            futures.add(executor.submit(task));
        }
        ready.await();
        start.countDown();
        for (Future<Integer> f : futures) {
            assertThat(f.get()).isEqualTo(200);
        }
        executor.shutdown();

        String cartBId = cartRepository.findByOwnerId(USER_B).orElseThrow().getId();
        List<CartItem> itemsB = cartItemRepository.findByCartIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(cartBId);
        assertThat(itemsB).hasSize(1);
        assertThat(itemsB.get(0).getQuantity()).isEqualTo(threads * 2);
    }

    @Test
    void scenario03StrictQuantityValidationAndMergeLimitAndPostCommitDegradation() throws Exception {
        // Seed SKU_1 with 80
        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 80 }
                                """.formatted(SKU_1)))
                .andExpect(status().isOk());

        List<String> invalidPayloads = List.of(
                """
                { "skuId": "%s", "quantity": 0 }
                """.formatted(SKU_1),
                """
                { "skuId": "%s", "quantity": -3 }
                """.formatted(SKU_1),
                """
                { "skuId": "%s", "quantity": 2.5 }
                """.formatted(SKU_1),
                """
                { "skuId": "%s", "quantity": 2.0 }
                """.formatted(SKU_1),
                """
                { "skuId": "%s", "quantity": 101 }
                """.formatted(SKU_1),
                """
                { "skuId": "not-a-uuid", "quantity": 1 }
                """
        );

        for (String payload : invalidPayloads) {
            mockMvc.perform(post("/api/cart/items")
                            .with(customerUser(USER_A))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("INVALID"));
        }

        // Merge exceeding 100 -> 409 CONFLICT, cart unchanged at 80
        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 30 }
                                """.formatted(SKU_1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        mockMvc.perform(get("/api/cart").with(customerUser(USER_A)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(80));

        // Shop confirms SKU unsellable -> 422 UNPROCESSABLE_ENTITY
        when(shopClient.batchGetSkus(anyCollection()))
                .thenReturn(Map.of(SKU_2, new ShopSkuInfo(SKU_2, SkuVerificationStatus.CONFIRMED_UNSELLABLE, null)));
        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 1 }
                                """.formatted(SKU_2)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("UNPROCESSABLE_ENTITY"));

        // Shop unreachable -> 503 SERVICE_UNAVAILABLE
        when(shopClient.batchGetSkus(anyCollection()))
                .thenReturn(Map.of(SKU_2, new ShopSkuInfo(SKU_2, SkuVerificationStatus.UNVERIFIED, null)));
        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 1 }
                                """.formatted(SKU_2)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("SERVICE_UNAVAILABLE"));

        // Post-commit Shop failure still returns 200 OK with UNKNOWN
        AtomicInteger callCount = new AtomicInteger(0);
        when(shopClient.batchGetSkus(anyCollection())).thenAnswer(inv -> {
            int call = callCount.incrementAndGet();
            Collection<String> ids = inv.getArgument(0);
            Map<String, ShopSkuInfo> map = new LinkedHashMap<>();
            for (String id : ids) {
                if (call == 1) {
                    map.put(id, new ShopSkuInfo(id, SkuVerificationStatus.CONFIRMED_SELLABLE,
                            new BigDecimal("50000.00")));
                } else {
                    map.put(id, new ShopSkuInfo(id, SkuVerificationStatus.UNVERIFIED, null));
                }
            }
            return map;
        });

        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 2 }
                                """.formatted(SKU_2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[1].availabilityStatus").value("UNKNOWN"))
                .andExpect(jsonPath("$.items[1].priceUnavailable").value(true))
                .andExpect(jsonPath("$.items[1].estimatedUnitPrice").isEmpty());
    }

    @Test
    void scenario04And12PatchOverwriteCasConcurrencyAndShopDependencyRules() throws Exception {
        MvcResult createResult = mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 5 }
                                """.formatted(SKU_1)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String itemId = createdJson.get("items").get(0).get("itemId").asString();

        // Missing expectedVersion -> 400 INVALID
        mockMvc.perform(patch("/api/cart/items/" + itemId)
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 6 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID"));

        // Negative or decimal expectedVersion -> 400 INVALID
        mockMvc.perform(patch("/api/cart/items/" + itemId)
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 6, "expectedVersion": -1 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID"));

        mockMvc.perform(patch("/api/cart/items/" + itemId)
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 6, "expectedVersion": 0.5 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID"));

        // No-op PATCH with matching version & same quantity keeps version at 0
        mockMvc.perform(patch("/api/cart/items/" + itemId)
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 5, "expectedVersion": 0 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(5))
                .andExpect(jsonPath("$.items[0].version").value(0));

        // No-op quantity with mismatched version still returns 409 CONFLICT
        mockMvc.perform(patch("/api/cart/items/" + itemId)
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 5, "expectedVersion": 9 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Session 1 increases quantity to 8 (version 0 -> 1)
        mockMvc.perform(patch("/api/cart/items/" + itemId)
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 8, "expectedVersion": 0 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(8))
                .andExpect(jsonPath("$.items[0].version").value(1));

        // Session 2 using stale expectedVersion 0 -> 409 CONFLICT, quantity remains 8
        mockMvc.perform(patch("/api/cart/items/" + itemId)
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 10, "expectedVersion": 0 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Shop goes down: increasing quantity -> 503 SERVICE_UNAVAILABLE
        when(shopClient.batchGetSkus(anyCollection()))
                .thenReturn(Map.of(SKU_1, new ShopSkuInfo(SKU_1, SkuVerificationStatus.UNVERIFIED, null)));

        mockMvc.perform(patch("/api/cart/items/" + itemId)
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 12, "expectedVersion": 1 }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("SERVICE_UNAVAILABLE"));

        // Shop goes down: decreasing quantity is ALLOWED (200 OK, version 1 -> 2)
        mockMvc.perform(patch("/api/cart/items/" + itemId)
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 3, "expectedVersion": 1 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.items[0].version").value(2))
                .andExpect(jsonPath("$.items[0].availabilityStatus").value("UNKNOWN"));
    }

    @Test
    void scenario05DeleteSingleAndClearCartAreSoftDeleteAndIdempotent() throws Exception {
        // Clear when cart does not exist -> 204
        mockMvc.perform(delete("/api/cart/items").with(customerUser(USER_A)))
                .andExpect(status().isNoContent());

        MvcResult res1 = mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 2 }
                                """.formatted(SKU_1)))
                .andExpect(status().isOk())
                .andReturn();
        String item1Id = objectMapper.readTree(res1.getResponse().getContentAsString())
                .get("items").get(0).get("itemId").asString();

        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 4 }
                                """.formatted(SKU_2)))
                .andExpect(status().isOk());

        // Delete item1 while Shop is down -> 204, version bumped 0 -> 1, deletedAt set
        when(shopClient.batchGetSkus(anyCollection())).thenThrow(new RuntimeException("Shop offline"));

        mockMvc.perform(delete("/api/cart/items/" + item1Id).with(customerUser(USER_A)))
                .andExpect(status().isNoContent());

        CartItem deletedItem1 = cartItemRepository.findById(item1Id).orElseThrow();
        assertThat(deletedItem1.getDeletedAt()).isNotNull();
        assertThat(deletedItem1.getVersion()).isEqualTo(1L);

        // Repeat DELETE on already soft-deleted item of same owner -> 204 idempotent
        mockMvc.perform(delete("/api/cart/items/" + item1Id).with(customerUser(USER_A)))
                .andExpect(status().isNoContent());

        // Clear remaining items -> 204
        mockMvc.perform(delete("/api/cart/items").with(customerUser(USER_A)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/cart").with(customerUser(USER_A)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());

        // Re-adding soft-deleted SKU creates a brand new CartItem with a new itemId and version 0
        mockAllSkusSellable(new BigDecimal("150000.00"));
        MvcResult readdRes = mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 1 }
                                """.formatted(SKU_1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].version").value(0))
                .andReturn();
        String newItem1Id = objectMapper.readTree(readdRes.getResponse().getContentAsString())
                .get("items").get(0).get("itemId").asString();
        assertThat(newItem1Id).isNotEqualTo(item1Id);
    }

    @Test
    void scenario06And07And13GetCartDegradesGracefullyForUnavailableMissingAndUnverifiedSkus() throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 1 }
                                """.formatted(SKU_1)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 2 }
                                """.formatted(SKU_2)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 3 }
                                """.formatted(SKU_3)))
                .andExpect(status().isOk());

        // Partial Shop response: SKU_1 sellable, SKU_2 unsellable, SKU_3 unverified (timeout/missing)
        when(shopClient.batchGetSkus(anyCollection())).thenReturn(Map.of(
                SKU_1, new ShopSkuInfo(SKU_1, SkuVerificationStatus.CONFIRMED_SELLABLE, new BigDecimal("120000.00")),
                SKU_2, new ShopSkuInfo(SKU_2, SkuVerificationStatus.CONFIRMED_UNSELLABLE, null),
                SKU_3, new ShopSkuInfo(SKU_3, SkuVerificationStatus.UNVERIFIED, null)
        ));

        mockMvc.perform(get("/api/cart").with(customerUser(USER_A)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].availabilityStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$.items[0].priceUnavailable").value(false))
                .andExpect(jsonPath("$.items[0].estimatedUnitPrice").value(120000.0))
                .andExpect(jsonPath("$.items[1].availabilityStatus").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.items[1].priceUnavailable").value(true))
                .andExpect(jsonPath("$.items[1].estimatedUnitPrice").isEmpty())
                .andExpect(jsonPath("$.items[2].availabilityStatus").value("UNKNOWN"))
                .andExpect(jsonPath("$.items[2].priceUnavailable").value(true))
                .andExpect(jsonPath("$.items[2].estimatedUnitPrice").isEmpty());

        // Confirmed missing SKU also maps to UNAVAILABLE
        when(shopClient.batchGetSkus(anyCollection())).thenReturn(Map.of(
                SKU_1, new ShopSkuInfo(SKU_1, SkuVerificationStatus.CONFIRMED_MISSING, null),
                SKU_2, new ShopSkuInfo(SKU_2, SkuVerificationStatus.UNVERIFIED, null),
                SKU_3, new ShopSkuInfo(SKU_3, SkuVerificationStatus.UNVERIFIED, null)
        ));

        mockMvc.perform(get("/api/cart").with(customerUser(USER_A)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].availabilityStatus").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.items[1].availabilityStatus").value("UNKNOWN"))
                .andExpect(jsonPath("$.items[2].availabilityStatus").value("UNKNOWN"));
    }

    @Test
    void scenario08And09CrossUserIsolationAndSelectedItemsEndpoint() throws Exception {
        MvcResult resA = mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 2 }
                                """.formatted(SKU_1)))
                .andExpect(status().isOk())
                .andReturn();
        String itemA = objectMapper.readTree(resA.getResponse().getContentAsString())
                .get("items").get(0).get("itemId").asString();

        MvcResult resB = mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(USER_B))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": 5 }
                                """.formatted(SKU_2)))
                .andExpect(status().isOk())
                .andReturn();
        String itemB = objectMapper.readTree(resB.getResponse().getContentAsString())
                .get("items").get(0).get("itemId").asString();

        // Customer B cannot PATCH or DELETE Customer A's item -> 404 NOT_FOUND
        mockMvc.perform(patch("/api/cart/items/" + itemA)
                        .with(customerUser(USER_B))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 1, "expectedVersion": 0 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mockMvc.perform(delete("/api/cart/items/" + itemA)
                        .with(customerUser(USER_B)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        // Customer B cannot read Customer A's selected-items -> 403 FORBIDDEN
        mockMvc.perform(get("/api/cart/users/" + USER_A + "/selected-items")
                        .with(customerUser(USER_B))
                        .param("ids", itemA))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        // Owner A can read own selected-items -> 200 OK
        mockMvc.perform(get("/api/cart/users/" + USER_A + "/selected-items")
                        .with(customerUser(USER_A))
                        .param("ids", itemA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(USER_A))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].cartItemId").value(itemA))
                .andExpect(jsonPath("$.items[0].skuId").value(SKU_1))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].version").value(0));

        // Internal service (X-Service-Token) can read selected-items -> 200 OK
        mockMvc.perform(get("/api/cart/users/" + USER_A + "/selected-items")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .param("ids", itemA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].cartItemId").value(itemA));

        // Rejects whole request (404) if any requested id belongs to another user or is missing
        mockMvc.perform(get("/api/cart/users/" + USER_A + "/selected-items")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .param("ids", itemA, itemB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mockMvc.perform(get("/api/cart/users/" + USER_A + "/selected-items")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .param("ids", itemA, UUID.randomUUID().toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void scenario10And11OrderPlacedVersionMatchedCleanupAndConcurrentIdempotency() throws Exception {
        // Add 3 items to USER_A's cart:
        // - item1: purchased & unchanged (version 0) -> MUST be soft-deleted
        // - item2: modified after checkout snapshot (version 0 -> 1) -> MUST stay intact
        // - item3: not in purchasedItems -> MUST stay intact
        String item1Id = addItemAndGetId(USER_A, SKU_1, 2);
        String item2Id = addItemAndGetId(USER_A, SKU_2, 1);
        String item3Id = addItemAndGetId(USER_A, SKU_3, 4);

        // Customer updates item2 after checkout snapshot (version 0 -> 1)
        mockMvc.perform(patch("/api/cart/items/" + item2Id)
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "quantity": 5, "expectedVersion": 0 }
                                """))
                .andExpect(status().isOk());

        String orderId1 = UUID.randomUUID().toString();
        String orderPlacedPayload = """
                {
                  "orderId": "%s",
                  "userId": "%s",
                  "purchasedItems": [
                    {
                      "cartItemId": "%s",
                      "skuId": "%s",
                      "quantity": 2,
                      "version": 0
                    },
                    {
                      "cartItemId": "%s",
                      "skuId": "%s",
                      "quantity": 1,
                      "version": 0
                    }
                  ]
                }
                """.formatted(orderId1, USER_A, item1Id, SKU_1, item2Id, SKU_2);

        // Unauthenticated or customer JWT without X-Service-Token is rejected
        mockMvc.perform(post("/api/cart/events/order-placed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPlacedPayload))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/cart/events/order-placed")
                        .with(customerUser(USER_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPlacedPayload))
                .andExpect(status().isForbidden());

        // Valid service token -> 200 OK, item1 soft-deleted, item2 and item3 remain active
        mockMvc.perform(post("/api/cart/events/order-placed")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPlacedPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId1))
                .andExpect(jsonPath("$.outcome").value("COMPLETED"))
                .andExpect(jsonPath("$.duplicate").value(false));

        assertThat(cartItemRepository.findById(item1Id).orElseThrow().getDeletedAt()).isNotNull();
        assertThat(cartItemRepository.findById(item1Id).orElseThrow().getVersion()).isEqualTo(1L);
        assertThat(cartItemRepository.findById(item2Id).orElseThrow().getDeletedAt()).isNull();
        assertThat(cartItemRepository.findById(item2Id).orElseThrow().getQuantity()).isEqualTo(5);
        assertThat(cartItemRepository.findById(item3Id).orElseThrow().getDeletedAt()).isNull();

        // Duplicate replay of same orderId -> 200 OK, duplicate=true, no side effects
        mockMvc.perform(post("/api/cart/events/order-placed")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPlacedPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true));

        // Scenario 11: Concurrent duplicate OrderPlaced events with same orderId
        String orderId2 = UUID.randomUUID().toString();
        String concurrentPayload = """
                {
                  "orderId": "%s",
                  "userId": "%s",
                  "purchasedItems": [
                    {
                      "cartItemId": "%s",
                      "skuId": "%s",
                      "quantity": 4,
                      "version": 0
                    }
                  ]
                }
                """.formatted(orderId2, USER_A, item3Id, SKU_3);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Boolean>> tasks = List.of(
                () -> callOrderPlaced(concurrentPayload, ready, start),
                () -> callOrderPlaced(concurrentPayload, ready, start)
        );
        List<Future<Boolean>> futures = new ArrayList<>();
        for (Callable<Boolean> t : tasks) {
            futures.add(executor.submit(t));
        }
        ready.await();
        start.countDown();

        List<Boolean> duplicateFlags = new ArrayList<>();
        for (Future<Boolean> f : futures) {
            duplicateFlags.add(f.get());
        }
        executor.shutdown();

        assertThat(duplicateFlags).containsExactlyInAnyOrder(false, true);
        assertThat(processedOrderEventRepository.findById(orderId2)).isPresent();
        assertThat(cartItemRepository.findById(item3Id).orElseThrow().getDeletedAt()).isNotNull();
        assertThat(cartItemRepository.findById(item3Id).orElseThrow().getVersion()).isEqualTo(1L);
    }

    private Boolean callOrderPlaced(String payload, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        start.await();
        MvcResult result = mockMvc.perform(post("/api/cart/events/order-placed")
                        .header(JwtAndServiceAuthFilter.SERVICE_TOKEN_HEADER, SERVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("duplicate").asBoolean();
    }

    private String addItemAndGetId(String userId, String skuId, int qty) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/cart/items")
                        .with(customerUser(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "skuId": "%s", "quantity": %d }
                                """.formatted(skuId, qty)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode items = objectMapper.readTree(result.getResponse().getContentAsString()).get("items");
        for (JsonNode item : items) {
            if (skuId.equals(item.get("skuId").asString())) {
                return item.get("itemId").asString();
            }
        }
        throw new IllegalStateException("Added SKU not found in response: " + skuId);
    }
}
