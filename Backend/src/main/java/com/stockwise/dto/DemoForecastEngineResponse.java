package com.stockwise.dto;

import java.util.List;

public record DemoForecastEngineResponse(
        ForecastEngineResponse forecast,
        List<ForecastEngineResponse.WeeklyForecastPoint> historicalDemand,
        int syntheticSeed,
        int syntheticProductCount,
        String syntheticPattern,
        String dataLabel
) {
}
