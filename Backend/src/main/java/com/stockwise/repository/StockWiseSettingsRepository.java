package com.stockwise.repository;

import com.stockwise.entity.StockWiseSettings;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface StockWiseSettingsRepository extends JpaRepository<StockWiseSettings, Byte> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select settings from StockWiseSettings settings where settings.id = 1")
    Optional<StockWiseSettings> findSingletonForUpdate();
}
