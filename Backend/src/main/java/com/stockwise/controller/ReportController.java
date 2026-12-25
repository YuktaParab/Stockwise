package com.stockwise.controller;

import com.stockwise.dto.InventoryValuationResponse;
import com.stockwise.dto.LowStockReportResponse;
import com.stockwise.dto.SalesOrdersReportResponse;
import com.stockwise.dto.StockMovementReportResponse;
import com.stockwise.dto.SupplierReportResponse;
import com.stockwise.entity.MovementType;
import com.stockwise.service.ReportService;
import jakarta.validation.constraints.Positive;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@Validated
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/inventory-valuation")
    public InventoryValuationResponse inventoryValuation() {
        return reportService.inventoryValuation();
    }

    @GetMapping("/sales-orders")
    public SalesOrdersReportResponse salesOrders(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return reportService.salesOrders(startDate, endDate);
    }

    @GetMapping("/stock-movements")
    public StockMovementReportResponse stockMovements(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) @Positive Long productId,
            @RequestParam(required = false) MovementType movementType
    ) {
        return reportService.stockMovements(startDate, endDate, productId, movementType);
    }

    @GetMapping("/low-stock")
    public LowStockReportResponse lowStock() {
        return reportService.lowStock();
    }

    @GetMapping("/suppliers")
    public SupplierReportResponse suppliers(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return reportService.suppliers(startDate, endDate);
    }
}
