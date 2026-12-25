package com.stockwise.dto;

import java.time.LocalDate;
import java.util.List;

public record ForecastEngineResponse(
        Long productId,
        String status,
        String modelName,
        String quality,
        boolean baselineFallback,
        String message,
        int usableWeeks,
        int demandWeeks,
        List<WeeklyForecastPoint> weeklyForecast,
        ValidationMetrics metrics
) {

    public record WeeklyForecastPoint(
            LocalDate weekStart,
            double quantity
    ) {
    }

    public record ValidationMetrics(
            Double mae,
            Double rmse,
            Double wape,
            Double randomForestMae,
            Double randomForestRmse,
            Double randomForestWape,
            Double baselineMae,
            Double baselineRmse,
            Double baselineWape,
            Integer validationSamples
    ) {
    }
}
