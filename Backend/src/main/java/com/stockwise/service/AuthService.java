package com.stockwise.service;

import com.stockwise.dto.AuthResponse;
import com.stockwise.dto.AuthUserResponse;
import com.stockwise.dto.LoginRequest;
import com.stockwise.dto.RegisterRequest;
import com.stockwise.entity.User;
import com.stockwise.entity.UserRole;
import com.stockwise.exception.EmailAlreadyExistsException;
import com.stockwise.exception.InvalidCredentialsException;
import com.stockwise.exception.InvalidRequestException;
import com.stockwise.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        ensurePasswordByteLength(request.password());
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException();
        }

        User user = new User(
                request.fullName().trim(),
                email,
                passwordEncoder.encode(request.password()),
                UserRole.STAFF
        );
        return saveAndCreateResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidCredentialsException();
        }
        User user = userRepository.findByEmail(normalizeEmail(request.email()))
                .orElseThrow(InvalidCredentialsException::new);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        return jwtService.createAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthUserResponse getCurrentUser(String email) {
        User user = userRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(InvalidCredentialsException::new);
        return AuthUserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public List<AuthUserResponse> getUsers() {
        return userRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(AuthUserResponse::from)
                .toList();
    }

    @Transactional
    public boolean bootstrapAdmin(RegisterRequest request) {
        ensurePasswordByteLength(request.password());
        if (userRepository.existsByRole(UserRole.ADMIN)) {
            return false;
        }

        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new IllegalStateException(
                    "The bootstrap administrator email is already used by a non-administrator account."
            );
        }

        User administrator = new User(
                request.fullName().trim(),
                email,
                passwordEncoder.encode(request.password()),
                UserRole.ADMIN
        );
        try {
            userRepository.saveAndFlush(administrator);
        } catch (DataIntegrityViolationException exception) {
            throw new EmailAlreadyExistsException();
        }
        return true;
    }

    private AuthResponse saveAndCreateResponse(User user) {
        try {
            User savedUser = userRepository.saveAndFlush(user);
            return jwtService.createAuthResponse(savedUser);
        } catch (DataIntegrityViolationException exception) {
            throw new EmailAlreadyExistsException();
        }
    }

    private void ensurePasswordByteLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRequestException("Password must be 72 UTF-8 bytes or fewer.");
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
