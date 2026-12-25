package com.stockwise.service;

import com.stockwise.config.StockIntelligenceProperties;
import com.stockwise.dto.DemandConfidence;
import com.stockwise.dto.OverstockAnalysisResponse;
import com.stockwise.dto.OverstockSeverity;
import com.stockwise.dto.ReorderRecommendationResponse;
import com.stockwise.dto.StockoutPredictionResponse;
import com.stockwise.dto.StockoutRisk;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Component
public class StockIntelligenceCalculator {

    private static final int DEMAND_SCALE = 8;
    private static final int DAYS_SCALE = 4;
    private static final int MAX_STOCK = Integer.MAX_VALUE;

    private final StockIntelligenceProperties properties;

    public StockIntelligenceCalculator(StockIntelligenceProperties properties) {
        this.properties = properties;
    }

    public int observationDays(LocalDate productCreated, LocalDate today) {
        LocalDate lookbackStart = today.minusDays(properties.lookbackDays() - 1L);
        LocalDate observationStart = productCreated.isAfter(lookbackStart) ? productCreated : lookbackStart;
        return Math.max(1, Math.toIntExact(ChronoUnit.DAYS.between(observationStart, today) + 1));
    }

    public DemandProfile demandProfile(
            long saleMovementUnits,
            long completedOrderFallbackUnits,
            int observationDays
    ) {
        long demandUnits = Math.addExact(saleMovementUnits, completedOrderFallbackUnits);
        BigDecimal averageDailyDemand = BigDecimal.valueOf(demandUnits)
                .divide(BigDecimal.valueOf(observationDays), DEMAND_SCALE, RoundingMode.HALF_UP);

        DemandConfidence confidence;
        if (observationDays < properties.minimumHistoryDays()) {
            confidence = DemandConfidence.LIMITED_HISTORY;
        } else if (demandUnits == 0) {
            confidence = DemandConfidence.NO_DEMAND;
        } else {
            confidence = DemandConfidence.SUFFICIENT;
        }

        return new DemandProfile(
                saleMovementUnits,
                completedOrderFallbackUnits,
                observationDays,
                averageDailyDemand,
                confidence
        );
    }

    public StockoutPredictionResponse stockout(
            Long productId,
            String productName,
            String sku,
            int currentStock,
            DemandProfile demand
    ) {
        BigDecimal daysUntilStockout = null;
        StockoutRisk risk = StockoutRisk.LOW;
        String explanation;

        if (demand.averageDailyDemand().signum() == 0) {
            explanation = demand.confidence() == DemandConfidence.LIMITED_HISTORY
                    ? "No sales were recorded during " + demand.observationDays()
                    + " observed days; demand history is too short to estimate stockout."
                    : "No sales were recorded during the observation window, so a demand-based stockout date is unavailable.";
        } else {
            BigDecimal exactDaysUntilStockout = estimateDays(currentStock, demand.averageDailyDemand());
            daysUntilStockout = exactDaysUntilStockout.setScale(DAYS_SCALE, RoundingMode.HALF_UP);
            risk = classifyStockoutRisk(exactDaysUntilStockout);
            explanation = "Estimated " + daysUntilStockout.toPlainString() + " days of stock remain at "
                    + demand.averageDailyDemand().toPlainString() + " units/day, using "
                    + demand.totalUnits() + " demand units across " + demand.observationDays()
                    + " observed days. Risk thresholds are 3, 7, and 14 days.";
            if (demand.confidence() == DemandConfidence.LIMITED_HISTORY) {
                explanation += " Demand history is limited; treat this estimate cautiously.";
            }
        }

        return new StockoutPredictionResponse(
                productId,
                productName,
                sku,
                currentStock,
                demand.saleMovementUnits(),
                demand.completedOrderFallbackUnits(),
                demand.observationDays(),
                demand.averageDailyDemand(),
                daysUntilStockout,
                risk,
                demand.confidence(),
                explanation
        );
    }

    public ReorderRecommendationResponse reorder(
            Long productId,
            String productName,
            String sku,
            int currentStock,
            DemandProfile demand,
            long pendingOrConfirmedOrderQuantity
    ) {
        return reorder(
                productId,
                productName,
                sku,
                currentStock,
                demand,
                pendingOrConfirmedOrderQuantity,
                properties.defaultLeadTimeDays(),
                properties.safetyStockDays(),
                properties.targetCoverageDays()
        );
    }

    public ReorderRecommendationResponse reorder(
            Long productId,
            String productName,
            String sku,
            int currentStock,
            DemandProfile demand,
            long pendingOrConfirmedOrderQuantity,
            int defaultLeadTimeDays,
            int safetyStockDays,
            int targetCoverageDays
    ) {
        int safetyStock = ceilingUnits(demand.averageDailyDemand(), safetyStockDays);
        int leadTimeDemand = ceilingUnits(demand.averageDailyDemand(), defaultLeadTimeDays);
        int reorderPoint = cappedAdd(leadTimeDemand, safetyStock);
        int targetStock = cappedAdd(
                ceilingUnits(demand.averageDailyDemand(), targetCoverageDays),
                safetyStock
        );
        int recommendedQuantity = 0;
        String explanation;

        if (demand.averageDailyDemand().signum() == 0) {
            explanation = "No positive demand was recorded; no demand-based purchase quantity is recommended.";
        } else if (currentStock <= reorderPoint) {
            recommendedQuantity = Math.max(0, targetStock - currentStock);
            explanation = "Average demand is " + demand.averageDailyDemand().toPlainString()
                    + " units/day. Using the configured " + defaultLeadTimeDays
                    + "-day fallback lead time and " + safetyStockDays
                    + " safety-stock days gives " + safetyStock + " safety units and a "
                    + reorderPoint + "-unit reorder point. Stock is replenished toward the "
                    + targetCoverageDays + "-day target (" + targetStock
                    + " units), for a recommendation of " + recommendedQuantity + " units.";
        } else {
            explanation = "Current stock (" + currentStock
                    + ") is above the " + reorderPoint + "-unit reorder point; no reorder is recommended.";
        }
        explanation += " Pending/confirmed orders total " + pendingOrConfirmedOrderQuantity
                + " units; they are already deducted from current stock at order creation and are not subtracted again.";
        if (demand.confidence() == DemandConfidence.LIMITED_HISTORY) {
            explanation += " Demand history is limited, so the estimate may change as history accumulates.";
        }

        return new ReorderRecommendationResponse(
                productId,
                productName,
                sku,
                currentStock,
                demand.averageDailyDemand(),
                defaultLeadTimeDays,
                "CONFIGURED_DEFAULT",
                safetyStockDays,
                safetyStock,
                reorderPoint,
                targetStock,
                pendingOrConfirmedOrderQuantity,
                recommendedQuantity,
                explanation
        );
    }

    public Optional<OverstockAnalysisResponse> overstock(
            Long productId,
            String productName,
            String sku,
            int currentStock,
            DemandProfile demand
    ) {
        int thresholdDays = properties.overstockThresholdDays();
        BigDecimal averageDailyDemand = demand.averageDailyDemand();
        BigDecimal estimatedDays = null;
        int targetStock;
        int excessQuantity;
        OverstockSeverity severity;
        String explanation;

        if (currentStock <= 0) {
            return Optional.empty();
        }

        if (averageDailyDemand.signum() == 0) {
            targetStock = 0;
            excessQuantity = currentStock;
            severity = OverstockSeverity.CRITICAL;
            explanation = "No sales were recorded during the observation window; all "
                    + excessQuantity + " on-hand units are excess until demand is established.";
        } else {
            BigDecimal exactEstimatedDays = estimateDays(currentStock, averageDailyDemand);
            if (exactEstimatedDays.compareTo(BigDecimal.valueOf(thresholdDays)) <= 0) {
                return Optional.empty();
            }
            estimatedDays = exactEstimatedDays.setScale(DAYS_SCALE, RoundingMode.HALF_UP);
            targetStock = ceilingUnits(averageDailyDemand, thresholdDays);
            excessQuantity = Math.max(0, currentStock - targetStock);
            severity = classifyOverstockSeverity(exactEstimatedDays);
            explanation = "Current stock covers an estimated " + estimatedDays.toPlainString()
                    + " days, exceeding the configured " + thresholdDays
                    + "-day threshold. About " + excessQuantity + " units exceed "
                    + targetStock + " units of threshold-period demand.";
        }
        if (demand.confidence() == DemandConfidence.LIMITED_HISTORY) {
            explanation += " Demand history is limited, so severity is provisional.";
        }

        return Optional.of(new OverstockAnalysisResponse(
                productId,
                productName,
                sku,
                currentStock,
                averageDailyDemand,
                estimatedDays,
                thresholdDays,
                targetStock,
                excessQuantity,
                severity,
                demand.confidence(),
                explanation
        ));
    }

    private StockoutRisk classifyStockoutRisk(BigDecimal daysUntilStockout) {
        if (daysUntilStockout.compareTo(BigDecimal.valueOf(3)) <= 0) {
            return StockoutRisk.CRITICAL;
        }
        if (daysUntilStockout.compareTo(BigDecimal.valueOf(7)) <= 0) {
            return StockoutRisk.HIGH;
        }
        if (daysUntilStockout.compareTo(BigDecimal.valueOf(14)) <= 0) {
            return StockoutRisk.MEDIUM;
        }
        return StockoutRisk.LOW;
    }

    private OverstockSeverity classifyOverstockSeverity(BigDecimal daysOfInventory) {
        if (daysOfInventory.compareTo(BigDecimal.valueOf(properties.criticalOverstockDays())) >= 0) {
            return OverstockSeverity.CRITICAL;
        }
        if (daysOfInventory.compareTo(BigDecimal.valueOf(properties.highOverstockDays())) >= 0) {
            return OverstockSeverity.HIGH;
        }
        return OverstockSeverity.MEDIUM;
    }

    private int ceilingUnits(BigDecimal dailyDemand, int days) {
        BigDecimal units = dailyDemand.multiply(BigDecimal.valueOf(days))
                .setScale(0, RoundingMode.CEILING);
        return units.compareTo(BigDecimal.valueOf(MAX_STOCK)) >= 0 ? MAX_STOCK : units.intValueExact();
    }

    private BigDecimal estimateDays(int stock, BigDecimal dailyDemand) {
        return BigDecimal.valueOf(stock).divide(dailyDemand, 8, RoundingMode.HALF_UP);
    }

    private int cappedAdd(int first, int second) {
        long sum = (long) first + second;
        return sum >= MAX_STOCK ? MAX_STOCK : (int) sum;
    }
}
