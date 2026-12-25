package com.stockwise;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwise.dto.LoginRequest;
import com.stockwise.dto.ProductRequest;
import com.stockwise.dto.StockMovementRequest;
import com.stockwise.entity.MovementReason;
import com.stockwise.entity.User;
import com.stockwise.entity.UserRole;
import com.stockwise.repository.InventoryMovementRepository;
import com.stockwise.repository.ProductRepository;
import com.stockwise.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InventoryIntegrationTest {

    private static final String TEST_PASSWORD = "StrongPassword123";
    private static final AtomicInteger ACCOUNT_NUMBER = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryMovementRepository movementRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @DynamicPropertySource
    static void configureJwtSecret(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("jwt.secret", () -> Base64.getEncoder().encodeToString(key));
    }

    @BeforeEach
    void clearInventoryData() {
        movementRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void stockInAndOutAreRecordedWithAuthenticatedPerformerAndHistory() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        long productId = createProduct(manager.token(), "Desk Lamp", "LAMP-001", 5);
        Map<String, Object> untrustedRequest = new HashMap<>();
        untrustedRequest.put("productId", productId);
        untrustedRequest.put("quantity", 5);
        untrustedRequest.put("reason", "PURCHASE");
        untrustedRequest.put("notes", "Supplier delivery");
        untrustedRequest.put("stockBefore", 900);
        untrustedRequest.put("stockAfter", 901);
        untrustedRequest.put("performedBy", "attacker@example.com");

        MvcResult stockInResult = mockMvc.perform(post("/api/inventory/stock-in")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(untrustedRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.movementType", is("IN")))
                .andExpect(jsonPath("$.quantity", is(5)))
                .andExpect(jsonPath("$.stockBefore", is(0)))
                .andExpect(jsonPath("$.stockAfter", is(5)))
                .andExpect(jsonPath("$.performedBy", is(manager.email())))
                .andExpect(jsonPath("$.reason", is("PURCHASE")))
                .andReturn();

        assertTrue(objectMapper.readTree(stockInResult.getResponse().getContentAsString())
                .path("createdAt").isTextual());
        assertEquals(5, productRepository.findById(productId).orElseThrow().getCurrentStock());

        mockMvc.perform(post("/api/inventory/stock-out")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 3, MovementReason.SALE, "Customer order"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.movementType", is("OUT")))
                .andExpect(jsonPath("$.stockBefore", is(5)))
                .andExpect(jsonPath("$.stockAfter", is(2)))
                .andExpect(jsonPath("$.performedBy", is(manager.email())));

        mockMvc.perform(get("/api/inventory").header("Authorization", bearer(manager.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(2)))
                .andExpect(jsonPath("$[0].stockAfter", is(2)));
        mockMvc.perform(get("/api/inventory/product/" + productId)
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(2)));
        mockMvc.perform(delete("/api/products/" + productId)
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", is(
                        "A product with inventory movement history cannot be deleted."
                )));
        assertTrue(productRepository.existsById(productId));
    }

    @Test
    void invalidAndExcessiveStockOutRequestsDoNotChangeStockOrHistory() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        long productId = createProduct(manager.token(), "Cable", "CABLE-001", 4);

        mockMvc.perform(post("/api/inventory/stock-in")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 2, MovementReason.PURCHASE, null))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/inventory/stock-out")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 3, MovementReason.SALE, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("only 2 are available")));

        mockMvc.perform(post("/api/inventory/stock-out")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 0, MovementReason.SALE, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.quantity").exists());
        mockMvc.perform(post("/api/inventory/stock-in")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, -1, MovementReason.PURCHASE, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.quantity").exists());
        mockMvc.perform(post("/api/inventory/stock-out")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 1, MovementReason.PURCHASE, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("not valid for this stock movement")));

        assertEquals(2, productRepository.findById(productId).orElseThrow().getCurrentStock());
        assertEquals(1, movementRepository.count());
    }

    @Test
    void lowStockAndHealthEndpointsClassifyProductsUsingMinimumLevels() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        createProduct(manager.token(), "Critical", "HEALTH-001", 10);
        long belowMinimumId = createProduct(manager.token(), "Below", "HEALTH-002", 10);
        long warningId = createProduct(manager.token(), "Warning", "HEALTH-003", 10);
        long healthyId = createProduct(manager.token(), "Healthy", "HEALTH-004", 10);
        createProduct(manager.token(), "Zero Minimum", "HEALTH-005", 0);

        stockIn(manager.token(), belowMinimumId, 5);
        stockIn(manager.token(), warningId, 10);
        stockIn(manager.token(), healthyId, 11);

        AccountSession staff = sessionFor(UserRole.STAFF);
        MvcResult healthResult = mockMvc.perform(get("/api/inventory/health")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode health = objectMapper.readTree(healthResult.getResponse().getContentAsString());
        assertEquals(5, health.path("totalProducts").asInt());
        assertEquals(1, health.path("healthyProducts").asInt());
        assertEquals(1, health.path("warningProducts").asInt());
        assertEquals(3, health.path("criticalProducts").asInt());
        assertEquals(4, health.path("lowStockProducts").asInt());

        Map<String, String> statuses = new HashMap<>();
        for (JsonNode product : health.path("products")) {
            statuses.put(product.path("sku").asText(), product.path("healthStatus").asText());
        }
        assertEquals("CRITICAL", statuses.get("HEALTH-001"));
        assertEquals("CRITICAL", statuses.get("HEALTH-002"));
        assertEquals("WARNING", statuses.get("HEALTH-003"));
        assertEquals("HEALTHY", statuses.get("HEALTH-004"));
        assertEquals("CRITICAL", statuses.get("HEALTH-005"));

        mockMvc.perform(get("/api/inventory/low-stock")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lowStockCount", is(4)))
                .andExpect(jsonPath("$.message", containsString("Warning")))
                .andExpect(jsonPath("$.products.length()", is(4)));
        mockMvc.perform(get("/api/inventory/product/999999")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());
    }

    @Test
    void emptyInventoryReturnsEmptyHealthLowStockAndMovementResults() throws Exception {
        AccountSession staff = sessionFor(UserRole.STAFF);

        mockMvc.perform(get("/api/inventory/health")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProducts", is(0)))
                .andExpect(jsonPath("$.products.length()", is(0)));
        mockMvc.perform(get("/api/inventory/low-stock")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lowStockCount", is(0)))
                .andExpect(jsonPath("$.products.length()", is(0)));
        mockMvc.perform(get("/api/inventory/my-recent-movements")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(0)));
    }

    @Test
    void staffCanReadInventoryAndRecordStockOperationsWithoutOverselling() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        AccountSession admin = sessionFor(UserRole.ADMIN);
        AccountSession staff = sessionFor(UserRole.STAFF);
        long productId = createProduct(manager.token(), "Mouse", "MOUSE-001", 2);

        mockMvc.perform(get("/api/inventory").header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/inventory/low-stock").header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/inventory/health").header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/inventory/product/" + productId)
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/inventory/stock-in")
                        .header("Authorization", bearer(staff.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 2, MovementReason.PURCHASE, "Staff receipt"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.performedBy", is(staff.email())))
                .andExpect(jsonPath("$.stockAfter", is(2)));

        mockMvc.perform(post("/api/inventory/stock-in")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 2, MovementReason.PURCHASE, null))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/inventory/stock-out")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 1, MovementReason.SALE, null))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/inventory/stock-in")
                        .header("Authorization", bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 1, MovementReason.RETURN, null))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/inventory/stock-out")
                        .header("Authorization", bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 1, MovementReason.DAMAGE, null))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/inventory/stock-out")
                        .header("Authorization", bearer(staff.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 1, MovementReason.SALE, "Warehouse issue"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.performedBy", is(staff.email())))
                .andExpect(jsonPath("$.stockAfter", is(2)));
        mockMvc.perform(post("/api/inventory/stock-out")
                        .header("Authorization", bearer(staff.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 3, MovementReason.SALE, null))))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/inventory/my-recent-movements")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(2)))
                .andExpect(jsonPath("$[0].performedBy", is(staff.email())))
                .andExpect(jsonPath("$[1].performedBy", is(staff.email())));
        mockMvc.perform(post("/api/inventory/not-allowed")
                        .header("Authorization", bearer(staff.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        assertEquals(2, productRepository.findById(productId).orElseThrow().getCurrentStock());
    }

    @Test
    void simultaneousStockOutsCannotOversell() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        long productId = createProduct(manager.token(), "Bulk Item", "BULK-001", 1);
        stockIn(manager.token(), productId, 10);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> first = executor.submit(() ->
                    concurrentStockOut(manager.token(), productId, ready, start));
            Future<Integer> second = executor.submit(() ->
                    concurrentStockOut(manager.token(), productId, ready, start));

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            int firstStatus = first.get(15, TimeUnit.SECONDS);
            int secondStatus = second.get(15, TimeUnit.SECONDS);
            assertNotEquals(firstStatus, secondStatus);
            assertTrue(firstStatus == 201 || firstStatus == 409);
            assertTrue(secondStatus == 201 || secondStatus == 409);
            assertEquals(3, productRepository.findById(productId).orElseThrow().getCurrentStock());
            assertEquals(2, movementRepository.count());
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private int concurrentStockOut(
            String token,
            long productId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws Exception {
        ready.countDown();
        start.await();
        return mockMvc.perform(post("/api/inventory/stock-out")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, 7, MovementReason.SALE, null))))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private void stockIn(String token, long productId, int quantity) throws Exception {
        mockMvc.perform(post("/api/inventory/stock-in")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, quantity, MovementReason.PURCHASE, null))))
                .andExpect(status().isCreated());
    }

    private long createProduct(String token, String name, String sku, int minimumStockLevel) throws Exception {
        ProductRequest request = new ProductRequest(
                name,
                sku,
                null,
                "Inventory",
                new BigDecimal("10.00"),
                0,
                minimumStockLevel,
                null
        );
        MvcResult result = mockMvc.perform(post("/api/products")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("id").asLong();
    }

    private AccountSession sessionFor(UserRole role) throws Exception {
        String email = role.name().toLowerCase() + ACCOUNT_NUMBER.incrementAndGet() + "@example.com";
        userRepository.saveAndFlush(new User(
                role.name() + " User",
                email,
                passwordEncoder.encode(TEST_PASSWORD),
                role
        ));
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(email, TEST_PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("token")
                .asText();
        return new AccountSession(token, email);
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private record AccountSession(String token, String email) {
    }
}
