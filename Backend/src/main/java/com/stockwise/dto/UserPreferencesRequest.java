package com.stockwise.dto;

import com.stockwise.entity.DateDisplayFormat;
import jakarta.validation.constraints.NotNull;

public record UserPreferencesRequest(
        @NotNull(message = "A date display format is required.")
        DateDisplayFormat dateDisplayFormat,

        @NotNull(message = "Choose whether to show health cards.")
        Boolean showHealthCards,

        @NotNull(message = "Choose whether to show health distribution.")
        Boolean showHealthDistribution
) {
}
