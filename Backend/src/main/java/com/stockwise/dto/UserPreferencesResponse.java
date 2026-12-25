package com.stockwise.dto;

import com.stockwise.entity.User;

public record UserPreferencesResponse(
        String currencyCode,
        String dateDisplayFormat,
        boolean showHealthCards,
        boolean showHealthDistribution
) {
    public static UserPreferencesResponse from(User user) {
        return new UserPreferencesResponse(
                "INR",
                user.getDateDisplayFormat().name(),
                user.isDashboardShowHealthCards(),
                user.isDashboardShowHealthDistribution()
        );
    }
}
