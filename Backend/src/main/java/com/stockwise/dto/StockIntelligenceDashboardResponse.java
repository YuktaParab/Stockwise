package com.stockwise.dto;

import java.time.Instant;

public record StockIntelligenceDashboardResponse(
        int totalProductsAnalyzed,
        long criticalStockoutCount,
        long highRiskStockoutCount,
        long reorderRecommendationsCount,
        long overstockProductsCount,
        StockRiskCounts stockoutRiskCounts,
        int lookbackDays,
        int defaultLeadTimeDays,
        Instant generatedAt
) {
}
