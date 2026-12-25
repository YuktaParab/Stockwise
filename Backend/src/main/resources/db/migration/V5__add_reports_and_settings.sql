ALTER TABLE app_users
    ADD COLUMN token_version INT NOT NULL DEFAULT 0,
    ADD COLUMN date_display_format VARCHAR(16) NOT NULL DEFAULT 'DD_MM_YYYY',
    ADD COLUMN dashboard_show_health_cards BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN dashboard_show_health_distribution BOOLEAN NOT NULL DEFAULT TRUE,
    ADD CONSTRAINT chk_app_users_token_version CHECK (token_version >= 0),
    ADD CONSTRAINT chk_app_users_date_display_format
        CHECK (date_display_format IN ('DD_MM_YYYY', 'MM_DD_YYYY', 'YYYY_MM_DD'));

CREATE TABLE stockwise_settings (
    id TINYINT NOT NULL,
    default_low_stock_threshold INT NOT NULL,
    default_reorder_lead_time_days INT NOT NULL,
    safety_stock_days INT NOT NULL,
    target_stock_coverage_days INT NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_stockwise_settings PRIMARY KEY (id),
    CONSTRAINT chk_stockwise_settings_singleton CHECK (id = 1),
    CONSTRAINT chk_stockwise_settings_low_stock CHECK (default_low_stock_threshold >= 0),
    CONSTRAINT chk_stockwise_settings_lead_time CHECK (default_reorder_lead_time_days BETWEEN 1 AND 365),
    CONSTRAINT chk_stockwise_settings_safety_stock CHECK (safety_stock_days BETWEEN 0 AND 365),
    CONSTRAINT chk_stockwise_settings_coverage CHECK (target_stock_coverage_days BETWEEN 1 AND 365),
    CONSTRAINT chk_stockwise_settings_coverage_after_lead
        CHECK (target_stock_coverage_days >= default_reorder_lead_time_days + safety_stock_days)
);

INSERT INTO stockwise_settings (
    id,
    default_low_stock_threshold,
    default_reorder_lead_time_days,
    safety_stock_days,
    target_stock_coverage_days,
    updated_at
) VALUES (
    1,
    10,
    7,
    3,
    30,
    CURRENT_TIMESTAMP(6)
);
