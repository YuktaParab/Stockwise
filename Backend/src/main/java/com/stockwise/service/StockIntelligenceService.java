package com.stockwise.service;

import com.stockwise.config.StockIntelligenceProperties;
import com.stockwise.dto.CompletedOrderDemand;
import com.stockwise.dto.OpenOrderQuantity;
import com.stockwise.dto.OverstockAnalysisResponse;
import com.stockwise.dto.ReorderRecommendationResponse;
import com.stockwise.dto.SalesMovementDemand;
import com.stockwise.dto.StockIntelligenceDashboardResponse;
import com.stockwise.dto.StockRiskCounts;
import com.stockwise.dto.StockoutPredictionResponse;
import com.stockwise.dto.StockoutRisk;
import com.stockwise.entity.MovementReason;
import com.stockwise.entity.MovementType;
import com.stockwise.entity.OrderStatus;
import com.stockwise.entity.Product;
import com.stockwise.entity.StockWiseSettings;
import com.stockwise.repository.InventoryMovementRepository;
import com.stockwise.repository.OrderRepository;
import com.stockwise.repository.ProductRepository;
import com.stockwise.repository.StockWiseSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class StockIntelligenceService {

    private final ProductRepository productRepository;
    private final InventoryMovementRepository movementRepository;
    private final OrderRepository orderRepository;
    private final StockIntelligenceCalculator calculator;
    private final StockIntelligenceProperties properties;
    private final StockWiseSettingsRepository settingsRepository;

    public StockIntelligenceService(
            ProductRepository productRepository,
            InventoryMovementRepository movementRepository,
            OrderRepository orderRepository,
            StockIntelligenceCalculator calculator,
            StockIntelligenceProperties properties,
            StockWiseSettingsRepository settingsRepository
    ) {
        this.productRepository = productRepository;
        this.movementRepository = movementRepository;
        this.orderRepository = orderRepository;
        this.calculator = calculator;
        this.properties = properties;
        this.settingsRepository = settingsRepository;
    }

    @Transactional(readOnly = true)
    public List<StockoutPredictionResponse> getStockoutPredictions() {
        return analyze().stockouts().stream()
                .sorted(Comparator.comparingInt((StockoutPredictionResponse prediction) ->
                                prediction.risk().ordinal())
                        .thenComparing(prediction -> prediction.daysUntilStockout() == null
                                ? Double.MAX_VALUE
                                : prediction.daysUntilStockout().doubleValue())
                        .thenComparing(StockoutPredictionResponse::productName))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReorderRecommendationResponse> getReorderRecommendations() {
        return analyze().reorders().stream()
                .filter(recommendation -> recommendation.recommendedOrderQuantity() > 0)
                .sorted(Comparator.comparingInt(ReorderRecommendationResponse::recommendedOrderQuantity).reversed()
                        .thenComparing(ReorderRecommendationResponse::productName))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OverstockAnalysisResponse> getOverstockAnalysis() {
        return analyze().overstock().stream()
                .sorted(Comparator.comparingInt((OverstockAnalysisResponse analysis) -> analysis.severity().ordinal())
                        .reversed()
                        .thenComparing(OverstockAnalysisResponse::productName))
                .toList();
    }

    @Transactional(readOnly = true)
    public StockIntelligenceDashboardResponse getDashboardSummary() {
        Analysis analysis = analyze();
        long critical = analysis.stockouts().stream()
                .filter(prediction -> prediction.risk() == StockoutRisk.CRITICAL)
                .count();
        long high = analysis.stockouts().stream()
                .filter(prediction -> prediction.risk() == StockoutRisk.HIGH)
                .count();
        long medium = analysis.stockouts().stream()
                .filter(prediction -> prediction.risk() == StockoutRisk.MEDIUM)
                .count();
        long low = analysis.stockouts().stream()
                .filter(prediction -> prediction.risk() == StockoutRisk.LOW)
                .count();

        return new StockIntelligenceDashboardResponse(
                analysis.stockouts().size(),
                critical,
                high,
                analysis.reorders().stream()
                        .filter(recommendation -> recommendation.recommendedOrderQuantity() > 0)
                        .count(),
                analysis.overstock().size(),
                new StockRiskCounts(critical, high, medium, low),
                properties.lookbackDays(),
                analysis.settings().getDefaultReorderLeadTimeDays(),
                Instant.now()
        );
    }

    private Analysis analyze() {
        Instant now = Instant.now();
        StockWiseSettings settings = settingsRepository.findById((byte) 1)
                .orElseThrow(() -> new IllegalStateException("Inventory settings have not been initialized."));
        Instant lookbackStart = now.minus(Duration.ofDays(properties.lookbackDays()));
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        List<Product> products = productRepository.findAllByOrderByProductNameAsc();
        List<SalesMovementDemand> sales = movementRepository.findSalesDemandAfter(
                MovementType.OUT,
                MovementReason.SALE,
                lookbackStart
        );
        Set<String> cancelledOrderNumbers = new HashSet<>(
                orderRepository.findOrderNumbersByStatus(OrderStatus.CANCELLED)
        );
        Map<Long, Long> movementUnits = new HashMap<>();
        Map<OrderProductKey, Long> orderMovementUnits = new HashMap<>();

        for (SalesMovementDemand movement : sales) {
            String linkedOrderNumber = linkedOrderNumber(movement.notes());
            if (linkedOrderNumber != null && cancelledOrderNumbers.contains(linkedOrderNumber)) {
                continue;
            }
            movementUnits.merge(movement.productId(), (long) movement.quantity(), Long::sum);
            if (linkedOrderNumber != null) {
                orderMovementUnits.merge(
                        new OrderProductKey(linkedOrderNumber, movement.productId()),
                        (long) movement.quantity(),
                        Long::sum
                );
            }
        }

        Map<Long, Long> completedOrderFallbackUnits = new HashMap<>();
        List<CompletedOrderDemand> completedDemand =
                orderRepository.findCompletedDemandAfter(OrderStatus.DELIVERED, lookbackStart);
        for (CompletedOrderDemand completedLine : completedDemand) {
            long representedUnits = orderMovementUnits.getOrDefault(
                    new OrderProductKey(completedLine.orderNumber(), completedLine.productId()),
                    0L
            );
            long fallbackUnits = Math.max(0, completedLine.quantity() - representedUnits);
            if (fallbackUnits > 0) {
                completedOrderFallbackUnits.merge(completedLine.productId(), fallbackUnits, Long::sum);
            }
        }

        Map<Long, Long> openOrderUnits = new HashMap<>();
        for (OpenOrderQuantity openOrder : orderRepository.sumQuantitiesByOpenOrderStatuses(
                List.of(OrderStatus.PENDING, OrderStatus.CONFIRMED)
        )) {
            openOrderUnits.put(openOrder.productId(), openOrder.quantity());
        }

        List<StockoutPredictionResponse> stockouts = new ArrayList<>();
        List<ReorderRecommendationResponse> reorders = new ArrayList<>();
        List<OverstockAnalysisResponse> overstock = new ArrayList<>();
        for (Product product : products) {
            int observationDays = calculator.observationDays(
                    product.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate(),
                    today
            );
            DemandProfile demand = calculator.demandProfile(
                    movementUnits.getOrDefault(product.getId(), 0L),
                    completedOrderFallbackUnits.getOrDefault(product.getId(), 0L),
                    observationDays
            );
            stockouts.add(calculator.stockout(
                    product.getId(),
                    product.getProductName(),
                    product.getSku(),
                    product.getCurrentStock(),
                    demand
            ));
            reorders.add(calculator.reorder(
                    product.getId(),
                    product.getProductName(),
                    product.getSku(),
                    product.getCurrentStock(),
                    demand,
                    openOrderUnits.getOrDefault(product.getId(), 0L),
                    settings.getDefaultReorderLeadTimeDays(),
                    settings.getSafetyStockDays(),
                    settings.getTargetStockCoverageDays()
            ));
            calculator.overstock(
                    product.getId(),
                    product.getProductName(),
                    product.getSku(),
                    product.getCurrentStock(),
                    demand
            ).ifPresent(overstock::add);
        }

        return new Analysis(stockouts, reorders, overstock, settings);
    }

    private String linkedOrderNumber(String notes) {
        if (notes == null || !notes.startsWith("Order ")) {
            return null;
        }
        String orderNumber = notes.substring("Order ".length()).trim();
        return orderNumber.isEmpty() ? null : orderNumber;
    }

    private record OrderProductKey(String orderNumber, Long productId) {
    }

    private record Analysis(
            List<StockoutPredictionResponse> stockouts,
            List<ReorderRecommendationResponse> reorders,
            List<OverstockAnalysisResponse> overstock,
            StockWiseSettings settings
    ) {
    }
}
