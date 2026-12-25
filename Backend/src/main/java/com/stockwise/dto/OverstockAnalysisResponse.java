package com.stockwise.dto;

import java.math.BigDecimal;

public record OverstockAnalysisResponse(
        Long productId,
        String productName,
        String sku,
        int currentStock,
        BigDecimal averageDailyDemand,
        BigDecimal estimatedDaysOfInventory,
        int thresholdDays,
        int targetStock,
        int excessQuantity,
        OverstockSeverity severity,
        DemandConfidence demandConfidence,
        String explanation
) {
}
