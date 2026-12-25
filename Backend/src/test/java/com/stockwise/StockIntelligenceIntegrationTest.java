package com.stockwise;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwise.dto.LoginRequest;
import com.stockwise.entity.CustomerOrder;
import com.stockwise.entity.InventoryMovement;
import com.stockwise.entity.MovementReason;
import com.stockwise.entity.MovementType;
import com.stockwise.entity.OrderItem;
import com.stockwise.entity.OrderStatus;
import com.stockwise.entity.Product;
import com.stockwise.entity.User;
import com.stockwise.entity.UserRole;
import com.stockwise.repository.InventoryMovementRepository;
import com.stockwise.repository.OrderRepository;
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
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StockIntelligenceIntegrationTest {

    private static final String TEST_PASSWORD = "StrongPassword123";
    private static final AtomicInteger ACCOUNT_NUMBER = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryMovementRepository movementRepository;

    @Autowired
    private OrderRepository orderRepository;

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
        registry.add("stockwise.forecasting.service-url", () -> "http://127.0.0.1:1");
    }

    @BeforeEach
    void clearIntelligenceData() {
        movementRepository.deleteAll();
        orderRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void staffCannotReadIntelligenceWhileManagersAndAdminsCan() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        AccountSession admin = sessionFor(UserRole.ADMIN);
        AccountSession staff = sessionFor(UserRole.STAFF);

        Product movementBacked = createProduct("Movement Backed", "STOCK-INT-1", 9);
        Product orderFallback = createProduct("Order Fallback", "STOCK-INT-2", 20);
        Product cancelledOrderProduct = createProduct("Cancelled Demand", "STOCK-INT-3", 55);
        Product overstock = createProduct("Excess Stock", "STOCK-INT-4", 200);

        addMovement(movementBacked, 3, "Order D-100", manager);
        addMovement(cancelledOrderProduct, 5, "Order C-100", manager);
        addMovement(cancelledOrderProduct, 5, "Cancellation of order C-100", manager,
                MovementType.IN, MovementReason.ORDER_CANCELLED);
        addMovement(overstock, 1, "Manual sale", manager);

        createOrder("D-100", OrderStatus.DELIVERED, movementBacked, 3, manager);
        createOrder("F-100", OrderStatus.DELIVERED, orderFallback, 2, manager);
        createOrder("C-100", OrderStatus.CANCELLED, cancelledOrderProduct, 5, manager);
        createOrder("P-100", OrderStatus.PENDING, movementBacked, 2, manager);

        mockMvc.perform(get("/api/intelligence/stockout")
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-1')].saleMovementUnits", is(List.of(3))))
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-1')].completedOrderFallbackUnits", is(List.of(0))))
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-1')].averageDailyDemand", is(List.of(3.0))))
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-1')].risk", is(List.of("CRITICAL"))))
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-2')].completedOrderFallbackUnits", is(List.of(2))))
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-2')].risk", is(List.of("MEDIUM"))))
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-3')].saleMovementUnits", is(List.of(0))))
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-3')].daysUntilStockout[0]").doesNotExist());
        mockMvc.perform(get("/api/intelligence/stockout")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/intelligence/reorders")
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-1')].recommendedOrderQuantity", is(List.of(90))))
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-1')].pendingOrConfirmedOrderQuantity", is(List.of(2))));
        mockMvc.perform(get("/api/intelligence/reorders")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/intelligence/overstock")
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-4')].severity", is(List.of("CRITICAL"))))
                .andExpect(jsonPath("$[?(@.sku == 'STOCK-INT-4')].excessQuantity", is(List.of(110))));
        mockMvc.perform(get("/api/intelligence/overstock")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/intelligence/dashboard")
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProductsAnalyzed", is(4)))
                .andExpect(jsonPath("$.criticalStockoutCount", is(1)))
                .andExpect(jsonPath("$.reorderRecommendationsCount", is(2)))
                .andExpect(jsonPath("$.overstockProductsCount", is(2)));
        mockMvc.perform(get("/api/intelligence/dashboard")
                        .header("Authorization", bearer(admin.token())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/intelligence/dashboard")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());
    }

    @Test
    void intelligenceRequiresAuthenticationAndHasNoWriteOperations() throws Exception {
        AccountSession staff = sessionFor(UserRole.STAFF);

        mockMvc.perform(get("/api/intelligence/dashboard"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/intelligence/dashboard")
                        .header("Authorization", bearer(staff.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void demandForecastingRoutesAreRestrictedToManagersAndAdmins() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        AccountSession admin = sessionFor(UserRole.ADMIN);
        AccountSession staff = sessionFor(UserRole.STAFF);
        for (int index = 1; index <= 5; index++) {
            createProduct("Demo Product " + index, "DEMO-" + index, 0);
        }

        mockMvc.perform(get("/api/forecasting/products")
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/forecasting/products")
                        .header("Authorization", bearer(admin.token())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/forecasting/products")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/forecasting/products/1")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/forecasting/products"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/forecasting/demo/products")
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));
        mockMvc.perform(get("/api/forecasting/demo/products")
                        .header("Authorization", bearer(admin.token())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/forecasting/demo/products")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/forecasting/demo/products/1")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/forecasting/demo/products"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void forecastingReturnsServiceUnavailableWhenPythonServiceIsOffline() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        Product target = createProduct("Offline Forecast Product 1", "OFFLINE-1", 0);
        for (int index = 2; index <= 5; index++) {
            createProduct("Offline Forecast Product " + index, "OFFLINE-" + index, 0);
        }

        mockMvc.perform(get("/api/forecasting/products/" + target.getId())
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail", containsString("forecasting service is unavailable")));
        mockMvc.perform(get("/api/forecasting/demo/products/" + target.getId())
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail", containsString("forecasting service is unavailable")));
    }

    @Test
    void demoCatalogConflictPreservesItsHttpStatusAndDetail() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);

        mockMvc.perform(get("/api/forecasting/demo/products")
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("at least 5 existing products")));
    }

    private Product createProduct(String name, String sku, int currentStock) {
        return productRepository.saveAndFlush(new Product(
                name,
                sku,
                null,
                "Intelligence",
                new BigDecimal("10.00"),
                currentStock,
                0,
                null
        ));
    }

    private void addMovement(Product product, int quantity, String notes, AccountSession performer) {
        addMovement(product, quantity, notes, performer, MovementType.OUT, MovementReason.SALE);
    }

    private void addMovement(
            Product product,
            int quantity,
            String notes,
            AccountSession performer,
            MovementType type,
            MovementReason reason
    ) {
        User user = userRepository.findByEmail(performer.email()).orElseThrow();
        int stockBefore = type == MovementType.OUT
                ? product.getCurrentStock() + quantity
                : product.getCurrentStock() - quantity;
        int stockAfter = product.getCurrentStock();
        movementRepository.saveAndFlush(new InventoryMovement(
                product,
                type,
                quantity,
                reason,
                notes,
                stockBefore,
                stockAfter,
                user
        ));
    }

    private void createOrder(
            String orderNumber,
            OrderStatus status,
            Product product,
            int quantity,
            AccountSession creator
    ) {
        CustomerOrder order = new CustomerOrder(
                orderNumber,
                "Intelligence Customer",
                "customer@example.com",
                "+1 (555) 123-4567",
                status,
                BigDecimal.valueOf(quantity * 10L),
                null,
                creator.email(),
                null
        );
        order.addItem(new OrderItem(
                product,
                quantity,
                new BigDecimal("10.00"),
                BigDecimal.valueOf(quantity * 10L)
        ));
        orderRepository.saveAndFlush(order);
    }

    private AccountSession sessionFor(UserRole role) throws Exception {
        String email = role.name().toLowerCase() + ACCOUNT_NUMBER.incrementAndGet() + "@intelligence.example";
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
