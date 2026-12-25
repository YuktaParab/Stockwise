package com.stockwise.dto;

import java.math.BigDecimal;

public record StockoutPredictionResponse(
        Long productId,
        String productName,
        String sku,
        int currentStock,
        long saleMovementUnits,
        long completedOrderFallbackUnits,
        int observationDays,
        BigDecimal averageDailyDemand,
        BigDecimal daysUntilStockout,
        StockoutRisk risk,
        DemandConfidence demandConfidence,
        String explanation
) {
}
