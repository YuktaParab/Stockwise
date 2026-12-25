package com.stockwise;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwise.dto.LoginRequest;
import com.stockwise.dto.OrderItemRequest;
import com.stockwise.dto.OrderRequest;
import com.stockwise.dto.OrderStatusRequest;
import com.stockwise.dto.ProductRequest;
import com.stockwise.dto.StockMovementRequest;
import com.stockwise.dto.SupplierRequest;
import com.stockwise.entity.MovementReason;
import com.stockwise.entity.OrderStatus;
import com.stockwise.entity.SupplierStatus;
import com.stockwise.entity.User;
import com.stockwise.entity.UserRole;
import com.stockwise.repository.InventoryMovementRepository;
import com.stockwise.repository.OrderRepository;
import com.stockwise.repository.ProductRepository;
import com.stockwise.repository.SupplierRepository;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DayFiveIntegrationTest {

    private static final String TEST_PASSWORD = "StrongPassword123";
    private static final AtomicInteger ACCOUNT_NUMBER = new AtomicInteger();
    private static final AtomicInteger PRODUCT_NUMBER = new AtomicInteger();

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
    private SupplierRepository supplierRepository;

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
    void clearDayFiveData() {
        movementRepository.deleteAll();
        orderRepository.deleteAll();
        supplierRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void supplierCanBeCreatedRetrievedUpdatedAndDeletedAndStaffIsReadOnly() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        AccountSession admin = sessionFor(UserRole.ADMIN);
        AccountSession staff = sessionFor(UserRole.STAFF);
        MvcResult created = mockMvc.perform(post("/api/suppliers")
                        .header("Authorization", bearer(admin.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(supplierRequest("ACTIVE", "Acme Supply"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.supplierName", is("Acme Supply")))
                .andExpect(jsonPath("$.status", is("ACTIVE")))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn();
        long supplierId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("id").asLong();

        mockMvc.perform(get("/api/suppliers").header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)));
        mockMvc.perform(get("/api/suppliers/" + supplierId)
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is((int) supplierId)));
        mockMvc.perform(put("/api/suppliers/" + supplierId)
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(supplierRequest("INACTIVE", "Acme Logistics"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.supplierName", is("Acme Logistics")))
                .andExpect(jsonPath("$.status", is("INACTIVE")));
        mockMvc.perform(post("/api/suppliers")
                        .header("Authorization", bearer(staff.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(supplierRequest("ACTIVE", "Forbidden"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/suppliers/" + supplierId)
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/suppliers/" + supplierId)
                        .header("Authorization", bearer(admin.token())))
                .andExpect(status().isNoContent());
    }

    @Test
    void orderUsesDatabasePricesDeductsStockAuditsAndProtectsReferencedSupplier() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        AccountSession staff = sessionFor(UserRole.STAFF);
        long productId = createProduct(manager.token(), "Wireless Mouse", "25.00");
        stockIn(manager.token(), productId, 8);
        long supplierId = createSupplier(manager.token(), "Mouse Supplier");

        OrderRequest request = orderRequest(
                supplierId,
                List.of(new OrderItemRequest(productId, 3)),
                "Customer order"
        );
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andExpect(jsonPath("$.totalAmount", is(75.0)))
                .andExpect(jsonPath("$.items[0].unitPrice", is(25.0)))
                .andExpect(jsonPath("$.items[0].subtotal", is(75.0)))
                .andExpect(jsonPath("$.createdBy", is(manager.email())))
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        long orderId = response.path("id").asLong();
        String orderNumber = response.path("orderNumber").asText();

        assertEquals(5, productRepository.findById(productId).orElseThrow().getCurrentStock());
        assertEquals(2, movementRepository.count());
        var saleMovement = movementRepository.findByProductIdOrderByCreatedAtDescIdDesc(productId).get(0);
        assertEquals(MovementReason.SALE, saleMovement.getReason());
        assertEquals("OUT", saleMovement.getMovementType().name());
        assertTrue(saleMovement.getNotes().contains(orderNumber));

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()", is(1)))
                .andExpect(jsonPath("$.items[0].quantity", is(3)))
                .andExpect(jsonPath("$.items[0].unitPrice", is(25.0)));
        mockMvc.perform(get("/api/orders").header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)));
        mockMvc.perform(get("/api/orders/customer/customer@example.com")
                        .header("Authorization", bearer(staff.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(1)));
        mockMvc.perform(delete("/api/suppliers/" + supplierId)
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("referenced by an existing order")));
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearer(staff.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/orders/" + orderId + "/status")
                        .header("Authorization", bearer(staff.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new OrderStatusRequest(OrderStatus.CANCELLED))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", bearer(manager.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PENDING")));
    }

    @Test
    void invalidOrInsufficientOrderRollsBackAllStockAndOrderChanges() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        long enoughStockProduct = createProduct(manager.token(), "In Stock", "15.00");
        long lowStockProduct = createProduct(manager.token(), "Low Stock", "20.00");
        stockIn(manager.token(), enoughStockProduct, 5);
        stockIn(manager.token(), lowStockProduct, 1);
        long movementCountBeforeOrder = movementRepository.count();

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(orderRequest(null, List.of(
                                new OrderItemRequest(enoughStockProduct, 2),
                                new OrderItemRequest(lowStockProduct, 2)
                        ), null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("only 1 units available")));

        assertEquals(0, orderRepository.count());
        assertEquals(movementCountBeforeOrder, movementRepository.count());
        assertEquals(5, productRepository.findById(enoughStockProduct).orElseThrow().getCurrentStock());

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(orderRequest(null, List.of(), null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.items").exists());
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(orderRequest(null, List.of(new OrderItemRequest(enoughStockProduct, 0)), null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['items[0].quantity']").exists());
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(orderRequest(null, List.of(new OrderItemRequest(999999L, 1)), null))))
                .andExpect(status().isNotFound());

        assertEquals(0, orderRepository.count());
        assertEquals(movementCountBeforeOrder, movementRepository.count());
    }

    @Test
    void invalidOrderStatusIsRejectedWithoutChangingOrderOrStock() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        long productId = createProduct(manager.token(), "Status Item", "8.00");
        stockIn(manager.token(), productId, 3);
        long orderId = createOrder(manager.token(), productId, 2);
        long movementCountBeforeUpdate = movementRepository.count();

        mockMvc.perform(put("/api/orders/" + orderId + "/status")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"NOT_A_STATUS\"}"))
                .andExpect(status().isBadRequest());

        assertEquals(OrderStatus.PENDING, orderRepository.findById(orderId).orElseThrow().getStatus());
        assertEquals(1, productRepository.findById(productId).orElseThrow().getCurrentStock());
        assertEquals(movementCountBeforeUpdate, movementRepository.count());
    }

    @Test
    void cancellationRestoresStockOnceAndCannotCancelShippedOrders() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        long productId = createProduct(manager.token(), "Cancel Item", "12.00");
        stockIn(manager.token(), productId, 10);
        long cancellableId = createOrder(manager.token(), productId, 4);
        int movementCountBeforeCancel = (int) movementRepository.count();

        mockMvc.perform(put("/api/orders/" + cancellableId + "/status")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new OrderStatusRequest(OrderStatus.CANCELLED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CANCELLED")));
        assertEquals(10, productRepository.findById(productId).orElseThrow().getCurrentStock());
        assertEquals(movementCountBeforeCancel + 1, movementRepository.count());
        var cancellation = movementRepository.findByProductIdOrderByCreatedAtDescIdDesc(productId).get(0);
        assertEquals(MovementReason.ORDER_CANCELLED, cancellation.getReason());
        assertTrue(cancellation.getNotes().contains("Cancellation of order"));

        mockMvc.perform(put("/api/orders/" + cancellableId + "/status")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new OrderStatusRequest(OrderStatus.CANCELLED))))
                .andExpect(status().isConflict());
        assertEquals(10, productRepository.findById(productId).orElseThrow().getCurrentStock());
        assertEquals(movementCountBeforeCancel + 1, movementRepository.count());

        long shippedId = createOrder(manager.token(), productId, 2);
        updateStatus(manager.token(), shippedId, OrderStatus.CONFIRMED);
        updateStatus(manager.token(), shippedId, OrderStatus.SHIPPED);
        int movementCountBeforeRejectedCancel = (int) movementRepository.count();
        mockMvc.perform(put("/api/orders/" + shippedId + "/status")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new OrderStatusRequest(OrderStatus.CANCELLED))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("Only PENDING or CONFIRMED")));
        assertEquals(8, productRepository.findById(productId).orElseThrow().getCurrentStock());
        assertEquals(movementCountBeforeRejectedCancel, movementRepository.count());

        updateStatus(manager.token(), shippedId, OrderStatus.DELIVERED);
        mockMvc.perform(put("/api/orders/" + shippedId + "/status")
                        .header("Authorization", bearer(manager.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new OrderStatusRequest(OrderStatus.CANCELLED))))
                .andExpect(status().isConflict());
        assertEquals(8, productRepository.findById(productId).orElseThrow().getCurrentStock());
        assertEquals(movementCountBeforeRejectedCancel, movementRepository.count());
    }

    @Test
    void simultaneousOrdersCannotOversellAProduct() throws Exception {
        AccountSession manager = sessionFor(UserRole.MANAGER);
        long productId = createProduct(manager.token(), "Race Item", "5.00");
        stockIn(manager.token(), productId, 5);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> first = executor.submit(() ->
                    concurrentOrder(manager.token(), productId, ready, start));
            Future<Integer> second = executor.submit(() ->
                    concurrentOrder(manager.token(), productId, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            int firstStatus = first.get(15, TimeUnit.SECONDS);
            int secondStatus = second.get(15, TimeUnit.SECONDS);
            assertTrue((firstStatus == 201 && secondStatus == 409)
                    || (firstStatus == 409 && secondStatus == 201));
            assertEquals(1, productRepository.findById(productId).orElseThrow().getCurrentStock());
            assertEquals(1, orderRepository.count());
            assertEquals(2, movementRepository.count());
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private int concurrentOrder(
            String token,
            long productId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws Exception {
        ready.countDown();
        start.await();
        return mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(orderRequest(null, List.of(new OrderItemRequest(productId, 4)), null))))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private long createOrder(String token, long productId, int quantity) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(orderRequest(null, List.of(new OrderItemRequest(productId, quantity)), null))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("id").asLong();
    }

    private void updateStatus(String token, long orderId, OrderStatus status) throws Exception {
        mockMvc.perform(put("/api/orders/" + orderId + "/status")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new OrderStatusRequest(status))))
                .andExpect(status().isOk());
    }

    private long createProduct(String token, String name, String price) throws Exception {
        int productNumber = PRODUCT_NUMBER.incrementAndGet();
        ProductRequest request = new ProductRequest(
                name,
                "DAY5-" + productNumber,
                null,
                "Orders",
                new BigDecimal(price),
                0,
                0,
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

    private void stockIn(String token, long productId, int quantity) throws Exception {
        mockMvc.perform(post("/api/inventory/stock-in")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StockMovementRequest(productId, quantity, MovementReason.PURCHASE, null))))
                .andExpect(status().isCreated());
    }

    private long createSupplier(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/suppliers")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(supplierRequest("ACTIVE", name))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("id").asLong();
    }

    private SupplierRequest supplierRequest(String status, String name) {
        return new SupplierRequest(
                name,
                "Supply Contact",
                "contact" + ACCOUNT_NUMBER.incrementAndGet() + "@supplier.example",
                "+1 (555) 123-4567",
                "100 Supply Street",
                SupplierStatus.valueOf(status)
        );
    }

    private OrderRequest orderRequest(Long supplierId, List<OrderItemRequest> items, String notes) {
        return new OrderRequest(
                "Example Customer",
                "customer@example.com",
                "+1 (555) 222-3333",
                supplierId,
                notes,
                items
        );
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
        String token = objectMapper.readTree(result.getResponse().getContentAsString()).path("token").asText();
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
