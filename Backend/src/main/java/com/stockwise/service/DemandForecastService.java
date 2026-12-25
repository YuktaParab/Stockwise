package com.stockwise.service;

import com.stockwise.dto.DemandForecastResponse;
import com.stockwise.dto.DemoDemandForecastResponse;
import com.stockwise.dto.DemoForecastEngineRequest;
import com.stockwise.dto.DemoForecastEngineResponse;
import com.stockwise.dto.DemoForecastProductOption;
import com.stockwise.dto.DeliveredDemandRow;
import com.stockwise.dto.ForecastEngineRequest;
import com.stockwise.dto.ForecastEngineResponse;
import com.stockwise.dto.ForecastProductOption;
import com.stockwise.entity.OrderStatus;
import com.stockwise.entity.Product;
import com.stockwise.entity.StockWiseSettings;
import com.stockwise.exception.ProductNotFoundException;
import com.stockwise.repository.OrderRepository;
import com.stockwise.repository.ProductRepository;
import com.stockwise.repository.StockWiseSettingsRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@Service
public class DemandForecastService {

    private static final String FORECAST_READY = "FORECAST_READY";
    private static final String DEMO_DATA_LABEL = "DEMO / SYNTHETIC DATA";
    private static final int MIN_DEMO_PRODUCTS = 5;
    private static final int MAX_DEMO_PRODUCTS = 10;
    private static final int DEMO_HISTORY_WEEKS = 52;
    private static final String DATE_LIMITATION = "Historical demand uses DELIVERED order-item quantities grouped "
            + "by order_date, not an actual shipment or delivery timestamp. Weekly forecasts assume demand is "
            + "evenly distributed across days for the 7-day and 30-day summaries; order_date may predate fulfillment.";
    private static final int MAX_STOCK = Integer.MAX_VALUE;

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final StockWiseSettingsRepository settingsRepository;
    private final RestClient forecastingClient;

    public DemandForecastService(
            ProductRepository productRepository,
            OrderRepository orderRepository,
            StockWiseSettingsRepository settingsRepository,
            RestClient.Builder restClientBuilder,
            @Value("${stockwise.forecasting.service-url}") String forecastingServiceUrl
    ) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.settingsRepository = settingsRepository;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(60));
        forecastingClient = restClientBuilder
                .baseUrl(forecastingServiceUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public List<ForecastProductOption> getProducts() {
        return productRepository.findAllByOrderByProductNameAsc().stream()
                .map(product -> new ForecastProductOption(
                        product.getId(),
                        product.getProductName(),
                        product.getSku(),
                        product.getCategory(),
                        product.getCurrentStock(),
                        product.getUnitPrice()
                ))
                .toList();
    }

    public List<DemoForecastProductOption> getDemoProducts() {
        return demoCatalog();
    }

    public DemandForecastResponse getForecast(Long productId) {
        Product target = productRepository.findById(productId)
                .orElseThrow(() -> new ProductNotFoundException(productId));
        List<Product> products = productRepository.findAllByOrderByProductNameAsc();
        Map<Long, NavigableMap<LocalDate, Long>> demandByProduct = orderRepository
                .findDeliveredDemand(OrderStatus.DELIVERED)
                .stream()
                .collect(Collectors.groupingBy(
                        DeliveredDemandRow::productId,
                        Collectors.toMap(
                                row -> mondayOf(row.orderDate().atZone(ZoneOffset.UTC).toLocalDate()),
                                row -> row.quantity() == null ? 0L : row.quantity(),
                                Math::addExact,
                                TreeMap::new
                        )
                ));

        LocalDate lastCompletedWeek = LocalDate.now(ZoneOffset.UTC)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .minusWeeks(1);
        List<ForecastEngineRequest.ProductDemandSeries> series = new ArrayList<>();
        List<ForecastEngineRequest.WeeklyDemandPoint> targetHistory = List.of();
        for (Product product : products) {
            NavigableMap<LocalDate, Long> weekly = demandByProduct.getOrDefault(product.getId(), new TreeMap<>());
            List<ForecastEngineRequest.WeeklyDemandPoint> denseHistory = denseHistory(weekly, lastCompletedWeek);
            series.add(new ForecastEngineRequest.ProductDemandSeries(
                    product.getId(),
                    product.getCategory(),
                    denseHistory
            ));
            if (product.getId().equals(productId)) {
                targetHistory = denseHistory;
            }
        }

        ForecastEngineResponse engineResponse = requestForecastEngine(
                new ForecastEngineRequest(productId, series),
                productId
        );
        if ("INSUFFICIENT_DATA".equals(engineResponse.status())) {
            return responseWithoutForecast(target, targetHistory, engineResponse);
        }

        if (!FORECAST_READY.equals(engineResponse.status())
                || engineResponse.weeklyForecast() == null
                || engineResponse.weeklyForecast().size() < 6
                || engineResponse.weeklyForecast().stream().anyMatch(point ->
                        point == null
                                || point.weekStart() == null
                                || !Double.isFinite(point.quantity())
                                || point.quantity() < 0)) {
            throw badGateway("The forecasting service returned an incomplete weekly forecast.");
        }
        LocalDate forecastStart = LocalDate.now(ZoneOffset.UTC);
        double forecastNext7Days = forecastForWindow(engineResponse.weeklyForecast(), forecastStart, 7);
        double forecastNext30Days = forecastForWindow(engineResponse.weeklyForecast(), forecastStart, 30);
        InventoryEstimate estimate = inventoryEstimate(target.getCurrentStock(), forecastNext30Days);

        return new DemandForecastResponse(
                target.getId(),
                target.getProductName(),
                target.getSku(),
                target.getCategory(),
                target.getUnitPrice(),
                target.getCurrentStock(),
                engineResponse.status(),
                engineResponse.modelName(),
                engineResponse.quality(),
                engineResponse.baselineFallback(),
                engineResponse.message(),
                targetHistory,
                engineResponse.weeklyForecast(),
                forecastNext7Days,
                forecastNext30Days,
                engineResponse.usableWeeks(),
                engineResponse.demandWeeks(),
                engineResponse.metrics(),
                estimate.risk(),
                estimate.daysUntilStockout(),
                estimate.stockoutDate(),
                estimate.leadTimeDays(),
                estimate.safetyStockDays(),
                estimate.safetyStockUnits(),
                estimate.reorderPoint(),
                estimate.targetStock(),
                estimate.recommendedQuantity(),
                estimate.explanation(),
                DATE_LIMITATION
        );
    }

    public DemoDemandForecastResponse getDemoForecast(Long productId) {
        List<DemoForecastProductOption> demoProducts = demoCatalog();
        DemoForecastProductOption target = demoProducts.stream()
                .filter(product -> product.id().equals(productId))
                .findFirst()
                .orElseThrow(() -> new ProductNotFoundException(productId));
        DemoForecastEngineRequest request = new DemoForecastEngineRequest(
                productId,
                demoProducts.stream()
                        .map(product -> new DemoForecastEngineRequest.DemoProductMetadata(
                                product.id(),
                                product.category()
                        ))
                        .toList()
        );
        DemoForecastEngineResponse engineResponse = requestDemoForecastEngine(request, productId);
        ForecastEngineResponse forecast = engineResponse.forecast();
        if (!FORECAST_READY.equals(forecast.status())
                || forecast.modelName() == null
                || forecast.quality() == null
                || forecast.message() == null
                || forecast.usableWeeks() != DEMO_HISTORY_WEEKS
                || forecast.weeklyForecast() == null
                || forecast.weeklyForecast().size() < 6
                || forecast.weeklyForecast().stream().anyMatch(point ->
                        point == null
                                || point.weekStart() == null
                                || !Double.isFinite(point.quantity())
                                || point.quantity() < 0)
                || engineResponse.historicalDemand() == null
                || engineResponse.historicalDemand().size() != DEMO_HISTORY_WEEKS
                || engineResponse.historicalDemand().stream().anyMatch(point ->
                        point == null
                                || point.weekStart() == null
                                || !Double.isFinite(point.quantity())
                                || point.quantity() < 0)
                || engineResponse.syntheticProductCount() != demoProducts.size()
                || engineResponse.syntheticProductCount() < MIN_DEMO_PRODUCTS
                || engineResponse.syntheticProductCount() > MAX_DEMO_PRODUCTS
                || !DEMO_DATA_LABEL.equals(engineResponse.dataLabel())
                || !List.of("STABLE", "SEASONAL", "FLUCTUATING")
                        .contains(engineResponse.syntheticPattern())
                || forecast.metrics() == null
                || forecast.metrics().mae() == null
                || forecast.metrics().rmse() == null
                || forecast.metrics().wape() == null
                || forecast.metrics().randomForestMae() == null
                || forecast.metrics().randomForestRmse() == null
                || forecast.metrics().randomForestWape() == null
                || forecast.metrics().baselineMae() == null
                || forecast.metrics().baselineRmse() == null
                || forecast.metrics().baselineWape() == null
                || forecast.metrics().validationSamples() == null
                || forecast.metrics().validationSamples() < 20) {
            throw badGateway("The local demo forecasting service returned an incomplete synthetic forecast.");
        }

        LocalDate forecastStart = LocalDate.now(ZoneOffset.UTC);
        return new DemoDemandForecastResponse(
                target.id(),
                target.productName(),
                target.sku(),
                target.category(),
                forecast.status(),
                forecast.modelName(),
                forecast.quality(),
                forecast.baselineFallback(),
                forecast.message(),
                engineResponse.historicalDemand(),
                forecast.weeklyForecast(),
                forecastForWindow(forecast.weeklyForecast(), forecastStart, 7),
                forecastForWindow(forecast.weeklyForecast(), forecastStart, 30),
                forecast.usableWeeks(),
                forecast.demandWeeks(),
                forecast.metrics(),
                engineResponse.syntheticSeed(),
                engineResponse.syntheticProductCount(),
                engineResponse.syntheticPattern(),
                engineResponse.dataLabel()
        );
    }

    private List<DemoForecastProductOption> demoCatalog() {
        List<DemoForecastProductOption> products = productRepository.findDemoForecastProducts();
        if (products.size() < MIN_DEMO_PRODUCTS) {
            throw new ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "Demo Mode requires at least 5 existing products; the catalog currently has "
                            + products.size() + "."
            );
        }
        return products.stream().limit(MAX_DEMO_PRODUCTS).toList();
    }

    private ForecastEngineResponse requestForecastEngine(ForecastEngineRequest request, Long productId) {
        try {
            ForecastEngineResponse response = forecastingClient.post()
                    .uri("/forecast")
                    .body(request)
                    .retrieve()
                    .body(ForecastEngineResponse.class);
            if (response == null
                    || response.productId() == null
                    || !response.productId().equals(productId)
                    || response.status() == null
                    || (!FORECAST_READY.equals(response.status())
                            && !"INSUFFICIENT_DATA".equals(response.status()))
                    || response.modelName() == null
                    || response.quality() == null
                    || response.message() == null
                    || response.usableWeeks() < 0
                    || response.demandWeeks() < 0
                    || response.weeklyForecast() == null
                    || ("INSUFFICIENT_DATA".equals(response.status()) && !response.weeklyForecast().isEmpty())) {
                throw badGateway("The local forecasting service returned an invalid response.");
            }
            return response;
        } catch (ResourceAccessException exception) {
            throw unavailable("The local demand-forecasting service is unavailable. Start it on 127.0.0.1:8001.");
        } catch (RestClientResponseException exception) {
            throw badGateway("The local forecasting service returned HTTP " + exception.getStatusCode().value() + ".");
        } catch (RestClientException exception) {
            throw badGateway("The local forecasting service returned an unreadable response.");
        }
    }

    private DemoForecastEngineResponse requestDemoForecastEngine(
            DemoForecastEngineRequest request,
            Long productId
    ) {
        try {
            DemoForecastEngineResponse response = forecastingClient.post()
                    .uri("/demo/forecast")
                    .body(request)
                    .retrieve()
                    .body(DemoForecastEngineResponse.class);
            if (response == null
                    || response.forecast() == null
                    || response.forecast().productId() == null
                    || !response.forecast().productId().equals(productId)) {
                throw badGateway("The local demo forecasting service returned an invalid response.");
            }
            return response;
        } catch (ResourceAccessException exception) {
            throw unavailable("The local demand-forecasting service is unavailable. Start it on 127.0.0.1:8001.");
        } catch (RestClientResponseException exception) {
            throw badGateway("The local demo forecasting service returned HTTP "
                    + exception.getStatusCode().value() + ".");
        } catch (RestClientException exception) {
            throw badGateway("The local demo forecasting service returned an unreadable response.");
        }
    }

    private DemandForecastResponse responseWithoutForecast(
            Product product,
            List<ForecastEngineRequest.WeeklyDemandPoint> history,
            ForecastEngineResponse engineResponse
    ) {
        return new DemandForecastResponse(
                product.getId(),
                product.getProductName(),
                product.getSku(),
                product.getCategory(),
                product.getUnitPrice(),
                product.getCurrentStock(),
                engineResponse.status(),
                engineResponse.modelName(),
                engineResponse.quality(),
                engineResponse.baselineFallback(),
                engineResponse.message(),
                history,
                List.of(),
                null,
                null,
                engineResponse.usableWeeks(),
                engineResponse.demandWeeks(),
                engineResponse.metrics(),
                "NOT_ESTIMATED",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                engineResponse.message(),
                DATE_LIMITATION
        );
    }

    private List<ForecastEngineRequest.WeeklyDemandPoint> denseHistory(
            NavigableMap<LocalDate, Long> demand,
            LocalDate lastCompletedWeek
    ) {
        if (demand.isEmpty() || demand.firstKey().isAfter(lastCompletedWeek)) {
            return List.of();
        }
        List<ForecastEngineRequest.WeeklyDemandPoint> history = new ArrayList<>();
        for (LocalDate week = demand.firstKey(); !week.isAfter(lastCompletedWeek); week = week.plusWeeks(1)) {
            history.add(new ForecastEngineRequest.WeeklyDemandPoint(week, demand.getOrDefault(week, 0L)));
        }
        return List.copyOf(history);
    }

    private LocalDate mondayOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private double forecastForWindow(
            List<ForecastEngineResponse.WeeklyForecastPoint> weeklyForecast,
            LocalDate start,
            int days
    ) {
        LocalDate end = start.plusDays(days);
        double total = 0;
        for (ForecastEngineResponse.WeeklyForecastPoint point : weeklyForecast) {
            LocalDate weekEnd = point.weekStart().plusWeeks(1);
            LocalDate overlapStart = point.weekStart().isAfter(start) ? point.weekStart() : start;
            LocalDate overlapEnd = weekEnd.isBefore(end) ? weekEnd : end;
            long overlapDays = Math.max(0, ChronoUnit.DAYS.between(overlapStart, overlapEnd));
            total += point.quantity() * overlapDays / 7.0;
        }
        return total;
    }

    private InventoryEstimate inventoryEstimate(int currentStock, double forecastNext30Days) {
        if (!Double.isFinite(forecastNext30Days) || forecastNext30Days <= 0) {
            return new InventoryEstimate(
                    "NOT_ESTIMATED",
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    "The selected forecast does not indicate positive 30-day demand; no demand-based stockout date or reorder quantity is estimated."
            );
        }

        StockWiseSettings settings = settingsRepository.findById((byte) 1)
                .orElseThrow(() -> new IllegalStateException("Inventory settings have not been initialized."));
        double dailyDemand = forecastNext30Days / 30.0;
        double daysUntilStockout = currentStock / dailyDemand;
        String risk = daysUntilStockout <= 3 ? "CRITICAL"
                : daysUntilStockout <= 7 ? "HIGH"
                : daysUntilStockout <= 14 ? "MEDIUM"
                : "LOW";
        LocalDate stockoutDate = LocalDate.now(ZoneOffset.UTC)
                .plusDays((long) Math.ceil(daysUntilStockout));
        int leadTimeDays = settings.getDefaultReorderLeadTimeDays();
        int safetyStockDays = settings.getSafetyStockDays();
        int safetyStockUnits = ceilingUnits(dailyDemand, safetyStockDays);
        int leadTimeDemand = ceilingUnits(dailyDemand, leadTimeDays);
        int reorderPoint = cappedAdd(leadTimeDemand, safetyStockUnits);
        int targetStock = cappedAdd(
                ceilingUnits(dailyDemand, settings.getTargetStockCoverageDays()),
                safetyStockUnits
        );
        int recommendedQuantity = currentStock <= reorderPoint
                ? Math.max(0, targetStock - currentStock)
                : 0;
        String explanation = "Uses the selected 30-day forecast (" + round(forecastNext30Days)
                + " units; " + round(dailyDemand) + " units/day), configured " + leadTimeDays
                + "-day lead time, " + safetyStockDays + " safety-stock days, and "
                + settings.getTargetStockCoverageDays() + "-day target coverage. Reorder point: "
                + reorderPoint + " units; recommended quantity: " + recommendedQuantity
                + ". This is advisory only; no stock or purchase order is changed.";
        return new InventoryEstimate(
                risk,
                daysUntilStockout,
                stockoutDate,
                leadTimeDays,
                safetyStockDays,
                safetyStockUnits,
                reorderPoint,
                targetStock,
                recommendedQuantity,
                explanation
        );
    }

    private int ceilingUnits(double dailyDemand, int days) {
        BigDecimal units = BigDecimal.valueOf(dailyDemand)
                .multiply(BigDecimal.valueOf(days))
                .setScale(0, RoundingMode.CEILING);
        return units.compareTo(BigDecimal.valueOf(MAX_STOCK)) >= 0 ? MAX_STOCK : units.intValueExact();
    }

    private int cappedAdd(int first, int second) {
        return (int) Math.min(MAX_STOCK, (long) first + second);
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private ResponseStatusException unavailable(String detail) {
        return new ResponseStatusException(SERVICE_UNAVAILABLE, detail);
    }

    private ResponseStatusException badGateway(String detail) {
        return new ResponseStatusException(BAD_GATEWAY, detail);
    }

    private record InventoryEstimate(
            String risk,
            Double daysUntilStockout,
            LocalDate stockoutDate,
            Integer leadTimeDays,
            Integer safetyStockDays,
            Integer safetyStockUnits,
            Integer reorderPoint,
            Integer targetStock,
            Integer recommendedQuantity,
            String explanation
    ) {
    }
}
