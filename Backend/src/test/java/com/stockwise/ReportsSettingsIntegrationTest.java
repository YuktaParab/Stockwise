package com.stockwise;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwise.entity.CustomerOrder;
import com.stockwise.entity.InventoryMovement;
import com.stockwise.entity.MovementReason;
import com.stockwise.entity.MovementType;
import com.stockwise.entity.OrderStatus;
import com.stockwise.entity.Product;
import com.stockwise.entity.Supplier;
import com.stockwise.entity.SupplierStatus;
import com.stockwise.entity.User;
import com.stockwise.entity.UserRole;
import com.stockwise.repository.InventoryMovementRepository;
import com.stockwise.repository.OrderRepository;
import com.stockwise.repository.ProductRepository;
import com.stockwise.repository.SupplierRepository;
import com.stockwise.repository.UserRepository;
import com.stockwise.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportsSettingsIntegrationTest {

    private static final String PASSWORD = "StrongPassword123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private InventoryMovementRepository movementRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private User administrator;
    private User manager;
    private User staff;

    @DynamicPropertySource
    static void configureJwtSecret(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("jwt.secret", () -> Base64.getEncoder().encodeToString(key));
    }

    @BeforeEach
    void resetData() {
        movementRepository.deleteAll();
        orderRepository.deleteAll();
        supplierRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
        resetInventorySettings();
        administrator = createUser("admin@example.com", UserRole.ADMIN);
        manager = createUser("manager@example.com", UserRole.MANAGER);
        staff = createUser("staff@example.com", UserRole.STAFF);
    }

    @AfterEach
    void restoreInventorySettings() {
        resetInventorySettings();
    }

    @Test
    void testProfileAppliesEveryFlywayMigrationAndSeedsV5Settings() {
        List<String> versions = jdbcTemplate.queryForList(
                "select version from flyway_schema_history where success = true and version is not null order by installed_rank",
                String.class
        );

        assertEquals(List.of("1", "2", "3", "4", "5"), versions);
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "select count(*) from stockwise_settings where id = 1",
                        Integer.class
                )
        );
    }

    @Test
    void staffCannotAccessReportsWhileManagersAndAdminsCan() throws Exception {
        Product low = saveProduct("Low stock", "LOW-1", "12.50", 2, 5);
        saveProduct("Healthy stock", "GOOD-1", "8.00", 8, 5);
        movementRepository.save(new InventoryMovement(
                low,
                MovementType.IN,
                4,
                MovementReason.PURCHASE,
                "delivery, reference",
                0,
                4,
                administrator
        ));

        mockMvc.perform(get("/api/reports/inventory-valuation").header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/inventory-valuation").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProducts", is(2)))
                .andExpect(jsonPath("$.totalInventoryUnits", is(10)))
                .andExpect(jsonPath("$.totalInventoryValue", is(89.0)));
        mockMvc.perform(get("/api/reports/inventory-valuation")
                        .header("Authorization", bearer(administrator)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/reports/low-stock").header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/low-stock").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lowStockProducts", is(1)))
                .andExpect(jsonPath("$.products[0].deficitQuantity", is(3)))
                .andExpect(jsonPath("$.products[0].stockStatus", is("CRITICAL")));

        String today = LocalDate.now(ZoneOffset.UTC).toString();
        mockMvc.perform(get("/api/reports/stock-movements")
                        .param("startDate", today)
                        .param("endDate", today)
                        .param("productId", String.valueOf(low.getId()))
                        .param("movementType", "IN")
                        .header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reports/stock-movements")
                        .param("startDate", today)
                        .param("endDate", today)
                        .param("productId", String.valueOf(low.getId()))
                        .param("movementType", "IN")
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalStockIn", is(4)))
                .andExpect(jsonPath("$.totalStockOut", is(0)))
                .andExpect(jsonPath("$.netMovement", is(4)))
                .andExpect(jsonPath("$.movements[0].reference", is("delivery, reference")));
    }

    @Test
    void salesAndSupplierReportsUseInclusiveDatesAndExcludeCancelledRevenue() throws Exception {
        Supplier supplier = supplierRepository.saveAndFlush(new Supplier(
                "North Supply",
                "Casey",
                "casey@example.com",
                "+1-555-0101",
                "Address",
                SupplierStatus.ACTIVE
        ));
        saveOrder("REP-1", OrderStatus.DELIVERED, "120.50", supplier);
        saveOrder("REP-2", OrderStatus.PENDING, "30.00", supplier);
        saveOrder("REP-3", OrderStatus.CANCELLED, "900.00", supplier);

        String today = LocalDate.now(ZoneOffset.UTC).toString();
        mockMvc.perform(get("/api/reports/sales-orders")
                        .param("startDate", today)
                        .param("endDate", today)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders", is(3)))
                .andExpect(jsonPath("$.totalSalesRevenue", is(150.5)))
                .andExpect(jsonPath("$.pendingOrders", is(1)))
                .andExpect(jsonPath("$.deliveredOrders", is(1)))
                .andExpect(jsonPath("$.cancelledOrders", is(1)));

        mockMvc.perform(get("/api/reports/suppliers")
                        .param("startDate", today)
                        .param("endDate", today)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suppliers[0].orderCount", is(3)))
                .andExpect(jsonPath("$.suppliers[0].deliveredOrderValue", is(120.5)));

        mockMvc.perform(get("/api/reports/sales-orders")
                        .param("startDate", today)
                        .param("endDate", LocalDate.now(ZoneOffset.UTC).minusDays(1).toString())
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void inventorySettingsPersistAndApplyToNewProductDefaults() throws Exception {
        String managerToken = bearer(manager);
        mockMvc.perform(put("/api/settings/inventory")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "defaultLowStockThreshold": 14,
                                  "defaultReorderLeadTimeDays": 6,
                                  "safetyStockDays": 2,
                                  "targetStockCoverageDays": 20
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultLowStockThreshold", is(14)))
                .andExpect(jsonPath("$.defaultReorderLeadTimeDays", is(6)));

        MvcResult productResult = mockMvc.perform(post("/api/products")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productName": "Configured default",
                                  "sku": "CONFIG-1",
                                  "category": "Test",
                                  "unitPrice": 15.25,
                                  "currentStock": 0
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.minimumStockLevel", is(14)))
                .andReturn();

        JsonNode product = objectMapper.readTree(productResult.getResponse().getContentAsString());
        assertEquals("Configured default", product.path("productName").asText());
        mockMvc.perform(get("/api/settings/inventory").header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.safetyStockDays", is(2)))
                .andExpect(jsonPath("$.targetStockCoverageDays", is(20)));
        mockMvc.perform(put("/api/settings/inventory")
                        .header("Authorization", bearer(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"defaultLowStockThreshold\":1,\"defaultReorderLeadTimeDays\":1,\"safetyStockDays\":0,\"targetStockCoverageDays\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void profilePreferencesPasswordAndRoleManagementEnforceOwnershipAndRevocation() throws Exception {
        String staffToken = bearer(staff);
        mockMvc.perform(put("/api/settings/profile")
                        .header("Authorization", staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Updated Staff\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName", is("Updated Staff")))
                .andExpect(jsonPath("$.role", is("STAFF")))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mockMvc.perform(get("/api/settings/profile").header("Authorization", staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName", is("Updated Staff")));

        mockMvc.perform(put("/api/settings/preferences")
                        .header("Authorization", staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dateDisplayFormat\":\"YYYY_MM_DD\",\"showHealthCards\":false,\"showHealthDistribution\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currencyCode", is("INR")))
                .andExpect(jsonPath("$.showHealthCards", is(false)));
        mockMvc.perform(get("/api/settings/preferences").header("Authorization", staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dateDisplayFormat", is("YYYY_MM_DD")))
                .andExpect(jsonPath("$.showHealthDistribution", is(true)));

        mockMvc.perform(get("/api/settings/users").header("Authorization", staffToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/settings/users/" + administrator.getId() + "/role")
                        .header("Authorization", bearer(administrator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"STAFF\"}"))
                .andExpect(status().isBadRequest());
        String oldManagerToken = bearer(manager);
        mockMvc.perform(put("/api/settings/users/" + manager.getId() + "/role")
                        .header("Authorization", bearer(administrator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"STAFF\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role", is("STAFF")));
        mockMvc.perform(get("/api/settings/profile").header("Authorization", oldManagerToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/settings/password")
                        .header("Authorization", staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "IncorrectPassword123",
                                  "newPassword": "NewStrongPassword456",
                                  "confirmNewPassword": "NewStrongPassword456"
                                }
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/settings/profile").header("Authorization", staffToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/settings/password")
                        .header("Authorization", staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "StrongPassword123",
                                  "newPassword": "NewStrongPassword456",
                                  "confirmNewPassword": "NewStrongPassword456"
                                }
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/settings/profile").header("Authorization", staffToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"staff@example.com\",\"password\":\"NewStrongPassword456\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void cannotDemoteTheLastAdministrator() throws Exception {
        userRepository.delete(manager);
        userRepository.delete(staff);
        userRepository.flush();

        mockMvc.perform(put("/api/settings/users/" + administrator.getId() + "/role")
                        .header("Authorization", bearer(administrator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isBadRequest());
    }

    private User createUser(String email, UserRole role) {
        return userRepository.saveAndFlush(new User(
                role.name() + " User",
                email,
                passwordEncoder.encode(PASSWORD),
                role
        ));
    }

    private void resetInventorySettings() {
        jdbcTemplate.update("""
                update stockwise_settings
                set default_low_stock_threshold = 10,
                    default_reorder_lead_time_days = 7,
                    safety_stock_days = 3,
                    target_stock_coverage_days = 30,
                    updated_at = current_timestamp
                where id = 1
                """);
    }

    private Product saveProduct(String name, String sku, String price, int stock, int minimum) {
        return productRepository.saveAndFlush(new Product(
                name,
                sku,
                null,
                "Test",
                new BigDecimal(price),
                stock,
                minimum,
                null
        ));
    }

    private void saveOrder(String number, OrderStatus status, String total, Supplier supplier) {
        orderRepository.saveAndFlush(new CustomerOrder(
                number,
                "Report Customer",
                "customer@example.com",
                "+1-555-0155",
                status,
                new BigDecimal(total),
                null,
                administrator.getEmail(),
                supplier
        ));
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.createAuthResponse(user).token();
    }
}
