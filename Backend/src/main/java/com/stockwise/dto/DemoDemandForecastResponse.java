package com.stockwise.dto;

import java.time.LocalDate;
import java.util.List;

public record DemoDemandForecastResponse(
        Long productId,
        String productName,
        String sku,
        String category,
        String forecastStatus,
        String modelName,
        String quality,
        boolean baselineFallback,
        String message,
        List<ForecastEngineResponse.WeeklyForecastPoint> historicalDemand,
        List<ForecastEngineResponse.WeeklyForecastPoint> weeklyForecast,
        Double forecastNext7Days,
        Double forecastNext30Days,
        int usableWeeks,
        int demandWeeks,
        ForecastEngineResponse.ValidationMetrics validationMetrics,
        int syntheticSeed,
        int syntheticProductCount,
        String syntheticPattern,
        String dataLabel
) {
}
