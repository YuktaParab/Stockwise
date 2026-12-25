package com.stockwise.service;

import com.stockwise.dto.InventorySettingsRequest;
import com.stockwise.dto.InventorySettingsResponse;
import com.stockwise.entity.StockWiseSettings;
import com.stockwise.exception.InvalidRequestException;
import com.stockwise.repository.StockWiseSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventorySettingsService {

    private static final byte SETTINGS_ID = 1;

    private final StockWiseSettingsRepository settingsRepository;

    public InventorySettingsService(StockWiseSettingsRepository settingsRepository) {
        this.settingsRepository = settingsRepository;
    }

    @Transactional(readOnly = true)
    public InventorySettingsResponse getSettings() {
        return InventorySettingsResponse.from(findSettings());
    }

    @Transactional
    public InventorySettingsResponse updateSettings(InventorySettingsRequest request) {
        StockWiseSettings settings = settingsRepository.findSingletonForUpdate()
                .orElseThrow(() -> new IllegalStateException("Inventory settings have not been initialized."));
        if (request.targetStockCoverageDays()
                < request.defaultReorderLeadTimeDays() + request.safetyStockDays()) {
            throw new InvalidRequestException(
                    "Target stock coverage must be at least lead time plus safety-stock days."
            );
        }
        settings.update(
                request.defaultLowStockThreshold(),
                request.defaultReorderLeadTimeDays(),
                request.safetyStockDays(),
                request.targetStockCoverageDays()
        );
        return InventorySettingsResponse.from(settings);
    }

    private StockWiseSettings findSettings() {
        return settingsRepository.findById(SETTINGS_ID)
                .orElseThrow(() -> new IllegalStateException("Inventory settings have not been initialized."));
    }
}
