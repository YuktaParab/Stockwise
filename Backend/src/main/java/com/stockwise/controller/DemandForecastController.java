package com.stockwise.controller;

import com.stockwise.dto.DemandForecastResponse;
import com.stockwise.dto.DemoDemandForecastResponse;
import com.stockwise.dto.DemoForecastProductOption;
import com.stockwise.dto.ForecastProductOption;
import com.stockwise.service.DemandForecastService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/forecasting")
public class DemandForecastController {

    private final DemandForecastService demandForecastService;

    public DemandForecastController(DemandForecastService demandForecastService) {
        this.demandForecastService = demandForecastService;
    }

    @GetMapping("/products")
    public List<ForecastProductOption> getProducts() {
        return demandForecastService.getProducts();
    }

    @GetMapping("/demo/products")
    public List<DemoForecastProductOption> getDemoProducts() {
        return demandForecastService.getDemoProducts();
    }

    @GetMapping("/demo/products/{productId}")
    public DemoDemandForecastResponse getDemoForecast(@PathVariable Long productId) {
        return demandForecastService.getDemoForecast(productId);
    }

    @GetMapping("/products/{productId}")
    public DemandForecastResponse getForecast(@PathVariable Long productId) {
        return demandForecastService.getForecast(productId);
    }
}
