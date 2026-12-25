package com.stockwise.controller;

import com.stockwise.dto.AuthUserResponse;
import com.stockwise.dto.InventorySettingsRequest;
import com.stockwise.dto.InventorySettingsResponse;
import com.stockwise.dto.PasswordChangeRequest;
import com.stockwise.dto.ProfileUpdateRequest;
import com.stockwise.dto.SettingsMessageResponse;
import com.stockwise.dto.UserPreferencesRequest;
import com.stockwise.dto.UserPreferencesResponse;
import com.stockwise.dto.UserRoleUpdateRequest;
import com.stockwise.service.InventorySettingsService;
import com.stockwise.service.SettingsService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final SettingsService settingsService;
    private final InventorySettingsService inventorySettingsService;

    public SettingsController(
            SettingsService settingsService,
            InventorySettingsService inventorySettingsService
    ) {
        this.settingsService = settingsService;
        this.inventorySettingsService = inventorySettingsService;
    }

    @GetMapping("/profile")
    public AuthUserResponse getProfile(@AuthenticationPrincipal Jwt jwt) {
        return settingsService.getProfile(jwt.getSubject());
    }

    @PutMapping("/profile")
    public AuthUserResponse updateProfile(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ProfileUpdateRequest request
    ) {
        return settingsService.updateProfile(jwt.getSubject(), request);
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.OK)
    public SettingsMessageResponse changePassword(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PasswordChangeRequest request
    ) {
        settingsService.changePassword(jwt.getSubject(), request);
        return new SettingsMessageResponse("Password changed. Sign in again with your new password.");
    }

    @GetMapping("/preferences")
    public UserPreferencesResponse getPreferences(@AuthenticationPrincipal Jwt jwt) {
        return settingsService.getPreferences(jwt.getSubject());
    }

    @PutMapping("/preferences")
    public UserPreferencesResponse updatePreferences(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UserPreferencesRequest request
    ) {
        return settingsService.updatePreferences(jwt.getSubject(), request);
    }

    @GetMapping("/inventory")
    public InventorySettingsResponse getInventorySettings() {
        return inventorySettingsService.getSettings();
    }

    @PutMapping("/inventory")
    public InventorySettingsResponse updateInventorySettings(
            @Valid @RequestBody InventorySettingsRequest request
    ) {
        return inventorySettingsService.updateSettings(request);
    }

    @GetMapping("/users")
    public List<AuthUserResponse> getUsers() {
        return settingsService.getUsers();
    }

    @PutMapping("/users/{id}/role")
    public AuthUserResponse updateUserRole(
            @PathVariable @Positive Long id,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UserRoleUpdateRequest request
    ) {
        return settingsService.updateUserRole(jwt.getSubject(), id, request.role());
    }
}
