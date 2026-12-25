package com.stockwise.controller;

import com.stockwise.dto.OverstockAnalysisResponse;
import com.stockwise.dto.ReorderRecommendationResponse;
import com.stockwise.dto.StockIntelligenceDashboardResponse;
import com.stockwise.dto.StockoutPredictionResponse;
import com.stockwise.service.StockIntelligenceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/intelligence")
public class StockIntelligenceController {

    private final StockIntelligenceService stockIntelligenceService;

    public StockIntelligenceController(StockIntelligenceService stockIntelligenceService) {
        this.stockIntelligenceService = stockIntelligenceService;
    }

    @GetMapping("/stockout")
    public List<StockoutPredictionResponse> getStockoutPredictions() {
        return stockIntelligenceService.getStockoutPredictions();
    }

    @GetMapping("/reorders")
    public List<ReorderRecommendationResponse> getReorderRecommendations() {
        return stockIntelligenceService.getReorderRecommendations();
    }

    @GetMapping("/overstock")
    public List<OverstockAnalysisResponse> getOverstockAnalysis() {
        return stockIntelligenceService.getOverstockAnalysis();
    }

    @GetMapping("/dashboard")
    public StockIntelligenceDashboardResponse getDashboardSummary() {
        return stockIntelligenceService.getDashboardSummary();
    }
}
