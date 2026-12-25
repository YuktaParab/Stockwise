package com.stockwise.dto;

import com.stockwise.entity.User;
import com.stockwise.entity.UserRole;

import java.time.Instant;

public record AuthUserResponse(Long id, String fullName, String email, UserRole role, Instant createdAt) {

    public static AuthUserResponse from(User user) {
        return new AuthUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getCreatedAt()
        );
    }
}
