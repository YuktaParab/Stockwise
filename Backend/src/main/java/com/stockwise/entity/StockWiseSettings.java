package com.stockwise.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "stockwise_settings")
public class StockWiseSettings {

    @Id
    private Byte id;

    @Column(name = "default_low_stock_threshold", nullable = false)
    private int defaultLowStockThreshold;

    @Column(name = "default_reorder_lead_time_days", nullable = false)
    private int defaultReorderLeadTimeDays;

    @Column(name = "safety_stock_days", nullable = false)
    private int safetyStockDays;

    @Column(name = "target_stock_coverage_days", nullable = false)
    private int targetStockCoverageDays;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StockWiseSettings() {
    }

    public void update(
            int defaultLowStockThreshold,
            int defaultReorderLeadTimeDays,
            int safetyStockDays,
            int targetStockCoverageDays
    ) {
        this.defaultLowStockThreshold = defaultLowStockThreshold;
        this.defaultReorderLeadTimeDays = defaultReorderLeadTimeDays;
        this.safetyStockDays = safetyStockDays;
        this.targetStockCoverageDays = targetStockCoverageDays;
        updatedAt = Instant.now();
    }

    public Byte getId() {
        return id;
    }

    public int getDefaultLowStockThreshold() {
        return defaultLowStockThreshold;
    }

    public int getDefaultReorderLeadTimeDays() {
        return defaultReorderLeadTimeDays;
    }

    public int getSafetyStockDays() {
        return safetyStockDays;
    }

    public int getTargetStockCoverageDays() {
        return targetStockCoverageDays;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
