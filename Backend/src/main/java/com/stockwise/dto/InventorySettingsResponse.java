package com.stockwise.dto;

import com.stockwise.entity.StockWiseSettings;

import java.time.Instant;

public record InventorySettingsResponse(
        int defaultLowStockThreshold,
        int defaultReorderLeadTimeDays,
        int safetyStockDays,
        int targetStockCoverageDays,
        Instant updatedAt
) {
    public static InventorySettingsResponse from(StockWiseSettings settings) {
        return new InventorySettingsResponse(
                settings.getDefaultLowStockThreshold(),
                settings.getDefaultReorderLeadTimeDays(),
                settings.getSafetyStockDays(),
                settings.getTargetStockCoverageDays(),
                settings.getUpdatedAt()
        );
    }
}
