package com.stockwise;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwise.dto.ProductRequest;
import com.stockwise.dto.LoginRequest;
import com.stockwise.entity.Product;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductIntegrationTest {

    private static final String TEST_PASSWORD = "StrongPassword123";
    private static final AtomicInteger ACCOUNT_NUMBER = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private InventoryMovementRepository movementRepository;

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
    void clearProductsAndUsers() {
        movementRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void managerCanCreateListSearchUpdateAndDeleteProducts() throws Exception {
        String managerToken = tokenFor(UserRole.MANAGER);
        ProductRequest createRequest = productRequest(
                "Desk Lamp",
                "lamp-101",
                "Warm LED desk lamp",
                "Lighting",
                "24.95",
                null,
                null,
                "Northwind Supply"
        );

        MvcResult createResult = mockMvc.perform(post("/api/products")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(createRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku", is("LAMP-101")))
                .andExpect(jsonPath("$.currentStock", is(0)))
                .andExpect(jsonPath("$.minimumStockLevel", is(10)))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();

        long productId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("id")
                .asLong();
        Product storedProduct = productRepository.findById(productId).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("24.95"), storedProduct.getUnitPrice());

        mockMvc.perform(get("/api/products").header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)))
                .andExpect(jsonPath("$[0].productName", is("Desk Lamp")));

        mockMvc.perform(get("/api/products/" + productId).header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is((int) productId)));

        mockMvc.perform(get("/api/products/search")
                        .param("keyword", "lamp")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)));

        mockMvc.perform(get("/api/products/search")
                        .param("keyword", "101")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sku", is("LAMP-101")));

        mockMvc.perform(get("/api/products/category/lighting")
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)));

        ProductRequest updateRequest = productRequest(
                "Desk Lamp Pro",
                "lamp-102",
                null,
                "Lighting",
                "34.50",
                0,
                3,
                null
        );
        mockMvc.perform(put("/api/products/" + productId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productName", is("Desk Lamp Pro")))
                .andExpect(jsonPath("$.sku", is("LAMP-102")))
                .andExpect(jsonPath("$.currentStock", is(0)))
                .andExpect(jsonPath("$.minimumStockLevel", is(3)))
                .andExpect(jsonPath("$.description").doesNotExist());

        mockMvc.perform(delete("/api/products/" + productId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/products/" + productId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    void duplicateSkuAndInvalidProductFieldsAreRejected() throws Exception {
        String adminToken = tokenFor(UserRole.ADMIN);
        ProductRequest firstProduct = productRequest(
                "Travel Mug",
                "mug-202",
                null,
                "Kitchen",
                "12.00",
                0,
                10,
                null
        );
        mockMvc.perform(post("/api/products")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(firstProduct)))
                .andExpect(status().isCreated());

        ProductRequest duplicateSku = productRequest(
                "Another Mug",
                " MUG-202 ",
                null,
                "Kitchen",
                "15.00",
                0,
                10,
                null
        );
        mockMvc.perform(post("/api/products")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(duplicateSku)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", is("A product with this SKU already exists.")));

        ProductRequest invalidProduct = productRequest(
                " ",
                " ",
                null,
                " ",
                "-1.00",
                -2,
                -1,
                null
        );
        mockMvc.perform(post("/api/products")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invalidProduct)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.productName").exists())
                .andExpect(jsonPath("$.errors.unitPrice").exists())
                .andExpect(jsonPath("$.errors.currentStock").exists())
                .andExpect(jsonPath("$.errors.minimumStockLevel").exists());
    }

    @Test
    void staffCanReadProductsButCannotChangeThem() throws Exception {
        String managerToken = tokenFor(UserRole.MANAGER);
        long productId = createProduct(managerToken, productRequest(
                "Notebook",
                "NOTE-303",
                null,
                "Stationery",
                "4.25",
                0,
                5,
                null
        ));
        String staffToken = tokenFor(UserRole.STAFF);

        mockMvc.perform(get("/api/products").header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)));

        mockMvc.perform(get("/api/products/" + productId).header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku", is("NOTE-303")))
                .andExpect(jsonPath("$.unitPrice", is(4.25)))
                .andExpect(jsonPath("$.currentStock", is(0)));

        mockMvc.perform(get("/api/products/search")
                        .param("keyword", "note")
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)));

        mockMvc.perform(get("/api/products/category/Stationery")
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)));

        ProductRequest changedProduct = productRequest(
                "Updated Notebook",
                "NOTE-304",
                null,
                "Stationery",
                "5.00",
                0,
                5,
                null
        );
        mockMvc.perform(post("/api/products")
                        .header("Authorization", bearer(staffToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(changedProduct)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/products/" + productId)
                        .header("Authorization", bearer(staffToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(changedProduct)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/products/" + productId)
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminAndManagerCanCreateProducts() throws Exception {
        String managerToken = tokenFor(UserRole.MANAGER);
        String adminToken = tokenFor(UserRole.ADMIN);
        ProductRequest managerProduct = productRequest(
                "Mouse",
                "MOUSE-401",
                null,
                "Accessories",
                "19.99",
                0,
                2,
                null
        );
        ProductRequest adminProduct = productRequest(
                "Keyboard",
                "KEY-402",
                null,
                "Accessories",
                "49.99",
                0,
                1,
                null
        );

        long managerProductId = createProduct(managerToken, managerProduct);
        long adminProductId = createProduct(adminToken, adminProduct);
        ProductRequest managerUpdate = productRequest(
                "Updated Mouse",
                "MOUSE-403",
                null,
                "Accessories",
                "21.00",
                0,
                2,
                null
        );
        ProductRequest adminUpdate = productRequest(
                "Updated Keyboard",
                "KEY-404",
                null,
                "Accessories",
                "52.00",
                0,
                1,
                null
        );

        mockMvc.perform(put("/api/products/" + managerProductId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(managerUpdate)))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/products/" + adminProductId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(adminUpdate)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/products/" + managerProductId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/products/" + adminProductId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isNoContent());
    }

    @Test
    void searchRequiresAKeywordAndMissingProductsReturnNotFound() throws Exception {
        String staffToken = tokenFor(UserRole.STAFF);

        mockMvc.perform(get("/api/products/search")
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/products/search")
                        .param("keyword", " ")
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", is("Search keyword must not be blank.")));

        mockMvc.perform(get("/api/products/999999")
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    void productCrudCannotBypassInventoryMovementHistory() throws Exception {
        String managerToken = tokenFor(UserRole.MANAGER);
        long productId = createProduct(managerToken, productRequest(
                "Tracked Item",
                "TRACK-501",
                null,
                "Tools",
                "8.00",
                0,
                4,
                null
        ));
        Product product = productRepository.findById(productId).orElseThrow();
        product.setCurrentStock(5);
        productRepository.saveAndFlush(product);

        ProductRequest stockChange = productRequest(
                "Tracked Item",
                "TRACK-501",
                null,
                "Tools",
                "8.00",
                7,
                4,
                null
        );
        mockMvc.perform(put("/api/products/" + productId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(stockChange)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Use inventory stock-in and stock-out operations to change current stock."
                ));

        ProductRequest productDetailsUpdate = productRequest(
                "Tracked Item",
                "TRACK-502",
                null,
                "Tools",
                "9.00",
                0,
                6,
                null
        );
        mockMvc.perform(put("/api/products/" + productId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(productDetailsUpdate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStock", is(5)))
                .andExpect(jsonPath("$.minimumStockLevel", is(6)));

        mockMvc.perform(post("/api/products")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(productRequest(
                                "Untracked Item",
                                "TRACK-503",
                                null,
                                "Tools",
                                "9.00",
                                1,
                                4,
                                null
                        ))))
                .andExpect(status().isBadRequest());
    }

    private long createProduct(String token, ProductRequest request) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/products")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        return response.path("id").asLong();
    }

    private String tokenFor(UserRole role) throws Exception {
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
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("token")
                .asText();
    }

    private ProductRequest productRequest(
            String productName,
            String sku,
            String description,
            String category,
            String unitPrice,
            Integer currentStock,
            Integer minimumStockLevel,
            String supplierName
    ) {
        return new ProductRequest(
                productName,
                sku,
                description,
                category,
                new BigDecimal(unitPrice),
                currentStock,
                minimumStockLevel,
                supplierName
        );
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
