package com.stockwise.dto;

import com.stockwise.entity.UserRole;
import jakarta.validation.constraints.NotNull;

public record UserRoleUpdateRequest(
        @NotNull(message = "A role is required.")
        UserRole role
) {
}
