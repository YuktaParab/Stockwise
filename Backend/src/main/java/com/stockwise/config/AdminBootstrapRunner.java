package com.stockwise.config;

import com.stockwise.dto.RegisterRequest;
import com.stockwise.entity.UserRole;
import com.stockwise.repository.UserRepository;
import com.stockwise.service.AuthService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AuthService authService;
    private final UserRepository userRepository;
    private final Validator validator;
    private final String email;
    private final String password;

    public AdminBootstrapRunner(
            AuthService authService,
            UserRepository userRepository,
            Validator validator,
            @Value("${app.bootstrap-admin.email}") String email,
            @Value("${app.bootstrap-admin.password}") String password
    ) {
        this.authService = authService;
        this.userRepository = userRepository;
        this.validator = validator;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        boolean hasEmail = !email.isBlank();
        boolean hasPassword = !password.isBlank();
        if (!hasEmail && !hasPassword) {
            return;
        }
        if (hasEmail != hasPassword) {
            throw new IllegalStateException(
                    "Set both BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD, or leave both unset."
            );
        }
        if (userRepository.existsByRole(UserRole.ADMIN)) {
            LOGGER.info("Administrator bootstrap skipped because an ADMIN account already exists.");
            return;
        }

        RegisterRequest request = new RegisterRequest("StockWise Administrator", email, password);
        Set<ConstraintViolation<RegisterRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String validationErrors = violations.stream()
                    .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                    .collect(Collectors.joining("; "));
            throw new IllegalStateException("Bootstrap administrator credentials are invalid: " + validationErrors);
        }

        if (authService.bootstrapAdmin(request)) {
            LOGGER.info("Initial ADMIN account created from bootstrap environment variables.");
        }
    }
}
