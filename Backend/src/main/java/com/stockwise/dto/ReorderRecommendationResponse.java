package com.stockwise.dto;

import java.math.BigDecimal;

public record ReorderRecommendationResponse(
        Long productId,
        String productName,
        String sku,
        int currentStock,
        BigDecimal averageDailyDemand,
        int leadTimeDays,
        String leadTimeSource,
        int safetyStockDays,
        int safetyStock,
        int reorderPoint,
        int targetStock,
        long pendingOrConfirmedOrderQuantity,
        int recommendedOrderQuantity,
        String explanation
) {
}
