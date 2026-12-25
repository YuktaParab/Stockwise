package com.stockwise;

import com.stockwise.config.StockIntelligenceProperties;
import com.stockwise.dto.DemandConfidence;
import com.stockwise.dto.OverstockSeverity;
import com.stockwise.dto.StockoutRisk;
import com.stockwise.service.DemandProfile;
import com.stockwise.service.StockIntelligenceCalculator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class StockIntelligenceCalculatorTest {

    private StockIntelligenceCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new StockIntelligenceCalculator(new StockIntelligenceProperties(
                90,
                14,
                7,
                3,
                30,
                90,
                120,
                180
        ));
    }

    @Test
    void calculatesDailyDemandAndFlagsLimitedHistory() {
        DemandProfile demand = calculator.demandProfile(12, 3, 5);

        assertEquals(15, demand.totalUnits());
        assertEquals(new BigDecimal("3.00000000"), demand.averageDailyDemand());
        assertEquals(DemandConfidence.LIMITED_HISTORY, demand.confidence());
        assertEquals(11, calculator.observationDays(LocalDate.now().minusDays(10), LocalDate.now()));
    }

    @Test
    void stockoutRiskUsesSpecifiedThreeSevenAndFourteenDayBoundaries() {
        DemandProfile oneUnitPerDay = calculator.demandProfile(14, 0, 14);

        assertEquals(StockoutRisk.CRITICAL, calculator.stockout(1L, "Critical", "C", 3, oneUnitPerDay).risk());
        assertEquals(StockoutRisk.HIGH, calculator.stockout(2L, "High", "H", 7, oneUnitPerDay).risk());
        assertEquals(StockoutRisk.MEDIUM, calculator.stockout(3L, "Medium", "M", 14, oneUnitPerDay).risk());
        assertEquals(StockoutRisk.LOW, calculator.stockout(4L, "Low", "L", 15, oneUnitPerDay).risk());
    }

    @Test
    void zeroDemandHasNoStockoutEstimateAndNoDemandReorder() {
        DemandProfile noDemand = calculator.demandProfile(0, 0, 30);

        var prediction = calculator.stockout(1L, "No demand", "N", 20, noDemand);
        var recommendation = calculator.reorder(1L, "No demand", "N", 20, noDemand, 0);

        assertNull(prediction.daysUntilStockout());
        assertEquals(StockoutRisk.LOW, prediction.risk());
        assertEquals(DemandConfidence.NO_DEMAND, prediction.demandConfidence());
        assertEquals(0, recommendation.recommendedOrderQuantity());
    }

    @Test
    void reorderPointSafetyStockAndTargetQuantityAreCalculatedFromConfiguredDays() {
        DemandProfile demand = calculator.demandProfile(20, 0, 10);
        var lowStock = calculator.reorder(1L, "Low", "L", 10, demand, 4);
        var normalStock = calculator.reorder(2L, "Normal", "N", 25, demand, 8);

        assertEquals(6, lowStock.safetyStock());
        assertEquals(20, lowStock.reorderPoint());
        assertEquals(66, lowStock.targetStock());
        assertEquals(56, lowStock.recommendedOrderQuantity());
        assertEquals(4, lowStock.pendingOrConfirmedOrderQuantity());
        assertEquals(0, normalStock.recommendedOrderQuantity());
    }

    @Test
    void reorderUsesPersistedInventorySettingsWhenProvided() {
        DemandProfile demand = calculator.demandProfile(20, 0, 10);
        var recommendation = calculator.reorder(1L, "Configured", "C", 10, demand, 0, 5, 2, 20);

        assertEquals(5, recommendation.leadTimeDays());
        assertEquals(2, recommendation.safetyStockDays());
        assertEquals(14, recommendation.reorderPoint());
        assertEquals(44, recommendation.targetStock());
        assertEquals(34, recommendation.recommendedOrderQuantity());
    }

    @Test
    void overstockDetectionHandlesCoverageSeverityAndZeroDemand() {
        DemandProfile oneUnitPerDay = calculator.demandProfile(14, 0, 14);
        var medium = calculator.overstock(1L, "Medium", "M", 100, oneUnitPerDay).orElseThrow();
        var high = calculator.overstock(2L, "High", "H", 130, oneUnitPerDay).orElseThrow();
        var critical = calculator.overstock(3L, "Critical", "C", 180, oneUnitPerDay).orElseThrow();
        var noDemand = calculator.overstock(
                4L,
                "No demand",
                "N",
                20,
                calculator.demandProfile(0, 0, 30)
        ).orElseThrow();

        assertEquals(OverstockSeverity.MEDIUM, medium.severity());
        assertEquals(10, medium.excessQuantity());
        assertEquals(OverstockSeverity.HIGH, high.severity());
        assertEquals(OverstockSeverity.CRITICAL, critical.severity());
        assertEquals(OverstockSeverity.CRITICAL, noDemand.severity());
        assertEquals(20, noDemand.excessQuantity());
        assertNull(noDemand.estimatedDaysOfInventory());
        assertFalse(calculator.overstock(5L, "Normal", "X", 90, oneUnitPerDay).isPresent());
    }
}
