package com.stockwise.service;

import com.stockwise.dto.InventoryValuationResponse;
import com.stockwise.dto.InventoryProductHealthResponse;
import com.stockwise.dto.LowStockProductReportRow;
import com.stockwise.dto.LowStockReportResponse;
import com.stockwise.dto.MovementReportRow;
import com.stockwise.dto.MovementTrendBucket;
import com.stockwise.dto.OrderReportRow;
import com.stockwise.dto.OrderStatusCount;
import com.stockwise.dto.ProductValuationRow;
import com.stockwise.dto.RevenueBucket;
import com.stockwise.dto.SalesOrdersReportResponse;
import com.stockwise.dto.StockMovementReportResponse;
import com.stockwise.dto.SupplierOrderTotals;
import com.stockwise.dto.SupplierReportResponse;
import com.stockwise.dto.SupplierReportRow;
import com.stockwise.entity.MovementType;
import com.stockwise.entity.OrderStatus;
import com.stockwise.entity.Product;
import com.stockwise.entity.Supplier;
import com.stockwise.exception.InvalidRequestException;
import com.stockwise.repository.InventoryMovementRepository;
import com.stockwise.repository.OrderRepository;
import com.stockwise.repository.ProductRepository;
import com.stockwise.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ReportService {

    private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");
    private static final String DAILY_INTERVAL = "DAY";
    private static final String MONTHLY_INTERVAL = "MONTH";

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final InventoryMovementRepository movementRepository;
    private final SupplierRepository supplierRepository;

    public ReportService(
            ProductRepository productRepository,
            OrderRepository orderRepository,
            InventoryMovementRepository movementRepository,
            SupplierRepository supplierRepository
    ) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.movementRepository = movementRepository;
        this.supplierRepository = supplierRepository;
    }

    @Transactional(readOnly = true)
    public InventoryValuationResponse inventoryValuation() {
        List<ProductValuationRow> rows = new ArrayList<>();
        long totalUnits = 0;
        BigDecimal totalValue = ZERO_MONEY;

        for (Product product : productRepository.findAllByOrderByProductNameAsc()) {
            BigDecimal stockValue = product.getUnitPrice()
                    .multiply(BigDecimal.valueOf(product.getCurrentStock()))
                    .setScale(2, RoundingMode.HALF_UP);
            rows.add(new ProductValuationRow(
                    product.getId(),
                    product.getProductName(),
                    product.getSku(),
                    product.getCurrentStock(),
                    product.getUnitPrice(),
                    stockValue
            ));
            totalUnits = Math.addExact(totalUnits, product.getCurrentStock());
            totalValue = totalValue.add(stockValue);
        }

        return new InventoryValuationResponse(rows.size(), totalUnits, totalValue, List.copyOf(rows));
    }

    @Transactional(readOnly = true)
    public SalesOrdersReportResponse salesOrders(LocalDate startDate, LocalDate endDate) {
        DateRange range = dateRange(startDate, endDate);
        List<OrderReportRow> orders = orderRepository.findReportRows(range.start(), range.endExclusive());
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) {
            counts.put(status, 0L);
        }
        Map<LocalDate, BigDecimal> revenueByPeriod = new HashMap<>();
        BigDecimal revenue = ZERO_MONEY;

        for (OrderReportRow order : orders) {
            counts.merge(order.status(), 1L, Long::sum);
            if (order.status() != OrderStatus.CANCELLED) {
                revenue = revenue.add(order.totalAmount());
                LocalDate date = LocalDate.ofInstant(order.orderDate(), ZoneOffset.UTC);
                LocalDate period = periodStart(date, range.trendInterval());
                revenueByPeriod.merge(period, order.totalAmount(), BigDecimal::add);
            }
        }

        List<OrderStatusCount> statusCounts = List.of(
                new OrderStatusCount(OrderStatus.PENDING, counts.get(OrderStatus.PENDING)),
                new OrderStatusCount(OrderStatus.CONFIRMED, counts.get(OrderStatus.CONFIRMED)),
                new OrderStatusCount(OrderStatus.SHIPPED, counts.get(OrderStatus.SHIPPED)),
                new OrderStatusCount(OrderStatus.DELIVERED, counts.get(OrderStatus.DELIVERED)),
                new OrderStatusCount(OrderStatus.CANCELLED, counts.get(OrderStatus.CANCELLED))
        );
        List<RevenueBucket> trend = revenueByPeriod.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new RevenueBucket(entry.getKey(), entry.getValue()))
                .toList();

        return new SalesOrdersReportResponse(
                orders.size(),
                revenue,
                counts.get(OrderStatus.PENDING),
                counts.get(OrderStatus.CONFIRMED),
                counts.get(OrderStatus.SHIPPED),
                counts.get(OrderStatus.DELIVERED),
                counts.get(OrderStatus.CANCELLED),
                range.trendInterval(),
                statusCounts,
                trend,
                orders
        );
    }

    @Transactional(readOnly = true)
    public StockMovementReportResponse stockMovements(
            LocalDate startDate,
            LocalDate endDate,
            Long productId,
            MovementType movementType
    ) {
        DateRange range = dateRange(startDate, endDate);
        List<MovementReportRow> movements = movementRepository.findReportRows(
                range.start(),
                range.endExclusive(),
                productId,
                movementType
        );
        Map<LocalDate, MovementTotals> movementByPeriod = new HashMap<>();
        long totalStockIn = 0;
        long totalStockOut = 0;

        for (MovementReportRow movement : movements) {
            LocalDate date = LocalDate.ofInstant(movement.createdAt(), ZoneOffset.UTC);
            MovementTotals totals = movementByPeriod.computeIfAbsent(
                    periodStart(date, range.trendInterval()),
                    ignored -> new MovementTotals()
            );
            if (movement.movementType() == MovementType.IN) {
                totalStockIn = Math.addExact(totalStockIn, movement.quantity());
                totals.stockIn = Math.addExact(totals.stockIn, movement.quantity());
            } else {
                totalStockOut = Math.addExact(totalStockOut, movement.quantity());
                totals.stockOut = Math.addExact(totals.stockOut, movement.quantity());
            }
        }

        List<MovementTrendBucket> trend = movementByPeriod.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new MovementTrendBucket(
                        entry.getKey(),
                        entry.getValue().stockIn,
                        entry.getValue().stockOut
                ))
                .toList();

        return new StockMovementReportResponse(
                totalStockIn,
                totalStockOut,
                totalStockIn - totalStockOut,
                range.trendInterval(),
                trend,
                movements
        );
    }

    @Transactional(readOnly = true)
    public LowStockReportResponse lowStock() {
        List<LowStockProductReportRow> products = productRepository.findAllLowStock().stream()
                .map(product -> new LowStockProductReportRow(
                        product.getId(),
                        product.getProductName(),
                        product.getSku(),
                        product.getCurrentStock(),
                        product.getMinimumStockLevel(),
                        Math.max(0, product.getMinimumStockLevel() - product.getCurrentStock()),
                        InventoryProductHealthResponse.from(product).healthStatus()
                ))
                .toList();
        long totalDeficit = products.stream()
                .mapToLong(LowStockProductReportRow::deficitQuantity)
                .sum();
        return new LowStockReportResponse(products.size(), totalDeficit, products);
    }

    @Transactional(readOnly = true)
    public SupplierReportResponse suppliers(LocalDate startDate, LocalDate endDate) {
        DateRange range = dateRange(startDate, endDate);
        Map<Long, SupplierOrderTotals> totalsBySupplier = new HashMap<>();
        for (SupplierOrderTotals totals : orderRepository.findSupplierOrderTotals(
                range.start(),
                range.endExclusive(),
                OrderStatus.DELIVERED
        )) {
            totalsBySupplier.put(totals.supplierId(), totals);
        }
        List<SupplierReportRow> suppliers = supplierRepository.findAllByOrderBySupplierNameAsc().stream()
                .map(supplier -> supplierRow(supplier, totalsBySupplier.get(supplier.getId())))
                .toList();
        return new SupplierReportResponse(suppliers);
    }

    private SupplierReportRow supplierRow(Supplier supplier, SupplierOrderTotals totals) {
        long orderCount = totals == null ? 0 : totals.orderCount();
        BigDecimal deliveredValue = totals == null || totals.deliveredOrderValue() == null
                ? ZERO_MONEY
                : totals.deliveredOrderValue();
        return new SupplierReportRow(
                supplier.getId(),
                supplier.getSupplierName(),
                supplier.getContactPerson(),
                supplier.getEmail(),
                supplier.getPhone(),
                orderCount,
                deliveredValue
        );
    }

    private DateRange dateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new InvalidRequestException("Start date must be on or before end date.");
        }
        Instant start = startDate == null ? null : startDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant endExclusive = endDate == null
                ? null
                : endDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        String trendInterval = startDate != null && endDate != null
                && ChronoUnit.DAYS.between(startDate, endDate) < 31
                ? DAILY_INTERVAL
                : MONTHLY_INTERVAL;
        return new DateRange(start, endExclusive, trendInterval);
    }

    private LocalDate periodStart(LocalDate date, String interval) {
        return DAILY_INTERVAL.equals(interval) ? date : date.withDayOfMonth(1);
    }

    private record DateRange(Instant start, Instant endExclusive, String trendInterval) {
    }

    private static final class MovementTotals {
        private long stockIn;
        private long stockOut;
    }
}
