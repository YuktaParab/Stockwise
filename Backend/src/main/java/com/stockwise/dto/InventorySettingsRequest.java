package com.stockwise.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record InventorySettingsRequest(
        @NotNull(message = "Default low-stock threshold is required.")
        @Min(value = 0, message = "Default low-stock threshold cannot be negative.")
        @Max(value = 1000000, message = "Default low-stock threshold is too large.")
        Integer defaultLowStockThreshold,

        @NotNull(message = "Default reorder lead time is required.")
        @Min(value = 1, message = "Lead time must be at least one day.")
        @Max(value = 365, message = "Lead time cannot exceed 365 days.")
        Integer defaultReorderLeadTimeDays,

        @NotNull(message = "Safety-stock days are required.")
        @Min(value = 0, message = "Safety-stock days cannot be negative.")
        @Max(value = 365, message = "Safety-stock days cannot exceed 365.")
        Integer safetyStockDays,

        @NotNull(message = "Target stock coverage is required.")
        @Min(value = 1, message = "Target coverage must be at least one day.")
        @Max(value = 365, message = "Target coverage cannot exceed 365 days.")
        Integer targetStockCoverageDays
) {
    @AssertTrue(message = "Target stock coverage must be at least lead time plus safety-stock days.")
    public boolean isTargetCoverageValid() {
        return defaultReorderLeadTimeDays == null
                || safetyStockDays == null
                || targetStockCoverageDays == null
                || targetStockCoverageDays >= defaultReorderLeadTimeDays + safetyStockDays;
    }
}
