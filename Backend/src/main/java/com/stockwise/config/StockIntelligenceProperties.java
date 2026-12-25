package com.stockwise.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "stockwise.intelligence")
public record StockIntelligenceProperties(
        @Min(1) @Max(365) int lookbackDays,
        @Min(1) @Max(365) int minimumHistoryDays,
        @Min(1) @Max(365) int defaultLeadTimeDays,
        @Min(0) @Max(365) int safetyStockDays,
        @Min(1) @Max(365) int targetCoverageDays,
        @Min(1) @Max(3650) int overstockThresholdDays,
        @Min(1) @Max(3650) int highOverstockDays,
        @Min(1) @Max(3650) int criticalOverstockDays
) {
    @AssertTrue(message = "Stock intelligence thresholds are inconsistent.")
    public boolean isValidThresholdConfiguration() {
        return minimumHistoryDays <= lookbackDays
                && targetCoverageDays >= defaultLeadTimeDays + safetyStockDays
                && overstockThresholdDays < highOverstockDays
                && highOverstockDays < criticalOverstockDays;
    }
}
