package com.stockwise.service;

import com.stockwise.dto.AuthUserResponse;
import com.stockwise.dto.PasswordChangeRequest;
import com.stockwise.dto.ProfileUpdateRequest;
import com.stockwise.dto.UserPreferencesRequest;
import com.stockwise.dto.UserPreferencesResponse;
import com.stockwise.entity.User;
import com.stockwise.entity.UserRole;
import com.stockwise.exception.InvalidCredentialsException;
import com.stockwise.exception.InvalidRequestException;
import com.stockwise.exception.LastAdministratorException;
import com.stockwise.exception.UserNotFoundException;
import com.stockwise.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

@Service
public class SettingsService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public SettingsService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public AuthUserResponse getProfile(String email) {
        return AuthUserResponse.from(findUserByEmail(email));
    }

    @Transactional
    public AuthUserResponse updateProfile(String email, ProfileUpdateRequest request) {
        User user = findUserByEmail(email);
        user.setFullName(request.fullName().trim());
        return AuthUserResponse.from(user);
    }

    @Transactional
    public void changePassword(String email, PasswordChangeRequest request) {
        if (!request.newPassword().equals(request.confirmNewPassword())) {
            throw new InvalidRequestException("New password and confirmation do not match.");
        }
        ensurePasswordByteLength(request.newPassword());
        User user = findUserByEmail(email);
        if (request.currentPassword().getBytes(StandardCharsets.UTF_8).length > 72
                || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.invalidateTokens();
    }

    @Transactional(readOnly = true)
    public UserPreferencesResponse getPreferences(String email) {
        return UserPreferencesResponse.from(findUserByEmail(email));
    }

    @Transactional
    public UserPreferencesResponse updatePreferences(String email, UserPreferencesRequest request) {
        User user = findUserByEmail(email);
        user.updatePreferences(
                request.dateDisplayFormat(),
                request.showHealthCards(),
                request.showHealthDistribution()
        );
        return UserPreferencesResponse.from(user);
    }

    @Transactional(readOnly = true)
    public List<AuthUserResponse> getUsers() {
        return userRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(AuthUserResponse::from)
                .toList();
    }

    @Transactional
    public AuthUserResponse updateUserRole(String administratorEmail, Long targetId, UserRole role) {
        User administrator = findUserByEmail(administratorEmail);
        List<User> administrators = userRepository.findAllByRoleForUpdate(UserRole.ADMIN);
        User lockedAdministrator = administrators.stream()
                .filter(user -> user.getId().equals(administrator.getId()))
                .findFirst()
                .orElseThrow(InvalidCredentialsException::new);
        if (lockedAdministrator.getRole() != UserRole.ADMIN) {
            throw new InvalidCredentialsException();
        }
        if (lockedAdministrator.getId().equals(targetId) && role != UserRole.ADMIN) {
            throw new InvalidRequestException("Administrators cannot demote their own account.");
        }

        User target = administrators.stream()
                .filter(user -> user.getId().equals(targetId))
                .findFirst()
                .orElseGet(() -> findUserForUpdate(targetId));
        if (target.getRole() == UserRole.ADMIN && role != UserRole.ADMIN && administrators.size() <= 1) {
            throw new LastAdministratorException();
        }

        if (target.getRole() != role) {
            target.setRole(role);
            target.invalidateTokens();
        }
        return AuthUserResponse.from(target);
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(InvalidCredentialsException::new);
    }

    private User findUserForUpdate(Long id) {
        return userRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new UserNotFoundException(id));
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
