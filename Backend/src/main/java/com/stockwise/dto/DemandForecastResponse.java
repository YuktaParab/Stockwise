package com.stockwise.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DemandForecastResponse(
        Long productId,
        String productName,
        String sku,
        String category,
        BigDecimal unitPrice,
        int currentStock,
        String forecastStatus,
        String modelName,
        String quality,
        boolean baselineFallback,
        String message,
        List<ForecastEngineRequest.WeeklyDemandPoint> historicalDemand,
        List<ForecastEngineResponse.WeeklyForecastPoint> weeklyForecast,
        Double forecastNext7Days,
        Double forecastNext30Days,
        int usableWeeks,
        int demandWeeks,
        ForecastEngineResponse.ValidationMetrics validationMetrics,
        String stockoutRisk,
        Double daysUntilStockout,
        LocalDate estimatedStockoutDate,
        Integer defaultLeadTimeDays,
        Integer safetyStockDays,
        Integer safetyStockUnits,
        Integer reorderPointUnits,
        Integer targetStockUnits,
        Integer recommendedReorderQuantity,
        String reorderExplanation,
        String demandDateLimitation
) {
}
