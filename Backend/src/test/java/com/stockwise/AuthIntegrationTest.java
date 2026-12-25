package com.stockwise;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwise.entity.User;
import com.stockwise.entity.UserRole;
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

import java.security.SecureRandom;
import java.util.Base64;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    private static final String STAFF_EMAIL = "staff@example.com";
    private static final String STAFF_PASSWORD = "StrongPassword123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    void clearUsers() {
        userRepository.deleteAll();
    }

    @Test
    void healthEndpointRemainsPublic() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UP")))
                .andExpect(jsonPath("$.application", is("StockWise")));
    }

    @Test
    void frontendOriginCanMakeAuthenticatedApiRequests() throws Exception {
        mockMvc.perform(options("/api/auth/me")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void registrationHashesPasswordDefaultsToStaffAndPersistsAccount() throws Exception {
        String response = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Taylor Stock",
                                  "email": "Taylor@Example.com",
                                  "password": "StrongPassword123",
                                  "role": "ADMIN"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role", is("STAFF")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode responseJson = objectMapper.readTree(response);
        String token = responseJson.path("token").asText();
        User savedUser = userRepository.findByEmail("taylor@example.com").orElseThrow();

        org.junit.jupiter.api.Assertions.assertNotEquals("StrongPassword123", savedUser.getPasswordHash());
        org.junit.jupiter.api.Assertions.assertTrue(
                passwordEncoder.matches("StrongPassword123", savedUser.getPasswordHash())
        );
        org.junit.jupiter.api.Assertions.assertEquals(UserRole.STAFF, savedUser.getRole());
        org.junit.jupiter.api.Assertions.assertNotNull(savedUser.getCreatedAt());

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is("taylor@example.com")))
                .andExpect(jsonPath("$.fullName", is("Taylor Stock")))
                .andExpect(jsonPath("$.role", is("STAFF")));
    }

    @Test
    void duplicateEmailReturnsConflictAndInvalidInputReturnsBadRequest() throws Exception {
        registerStaff();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("Another User", "STAFF@example.com", STAFF_PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", is("An account with this email already exists.")));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("A", "not-an-email", "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void loginIssuesTokenAndRejectsAnInvalidPassword() throws Exception {
        registerStaff();

        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "STAFF@example.com",
                                  "password": "StrongPassword123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.user.role", is("STAFF")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String token = objectMapper.readTree(response).path("token").asText();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is(STAFF_EMAIL)));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "staff@example.com",
                                  "password": "WrongPassword123"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail", is("Invalid email or password.")));
    }

    @Test
    void adminEndpointRejectsStaffAndAllowsAdmin() throws Exception {
        registerStaff();
        String staffToken = loginAndGetToken(STAFF_EMAIL, STAFF_PASSWORD);
        userRepository.saveAndFlush(new User(
                "StockWise Manager",
                "manager@example.com",
                passwordEncoder.encode("ManagerPassword123"),
                UserRole.MANAGER
        ));
        String managerToken = loginAndGetToken("manager@example.com", "ManagerPassword123");
        userRepository.saveAndFlush(new User(
                "StockWise Admin",
                "admin@example.com",
                passwordEncoder.encode("AdminPassword123"),
                UserRole.ADMIN
        ));
        String adminToken = loginAndGetToken("admin@example.com", "AdminPassword123");

        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail", is("You do not have permission to access this resource.")));

        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(3)));

        mockMvc.perform(get("/api/inventory/health")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/inventory/not-implemented")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/inventory/not-implemented")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/reports/not-implemented")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/reports/not-implemented")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/reports/not-implemented")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void protectedEndpointRejectsMissingToken() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized());
    }

    private void registerStaff() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("Taylor Stock", STAFF_EMAIL, STAFF_PASSWORD)))
                .andExpect(status().isCreated());
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("ignored", email, password)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("token").asText();
    }

    private String registerBody(String fullName, String email, String password) throws Exception {
        return objectMapper.writeValueAsString(new TestCredentials(fullName, email, password));
    }

    private record TestCredentials(String fullName, String email, String password) {
    }
}
