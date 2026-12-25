package com.stockwise.dto;

import java.time.Instant;

public record AuthResponse(String token, String tokenType, Instant expiresAt, AuthUserResponse user) {
}
