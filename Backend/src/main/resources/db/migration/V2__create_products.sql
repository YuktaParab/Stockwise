CREATE TABLE products (
    id BIGINT NOT NULL AUTO_INCREMENT,
    product_name VARCHAR(120) NOT NULL,
    sku VARCHAR(64) NOT NULL,
    description VARCHAR(1000),
    category VARCHAR(80) NOT NULL,
    unit_price DECIMAL(12, 2) NOT NULL,
    current_stock INT NOT NULL DEFAULT 0,
    minimum_stock_level INT NOT NULL DEFAULT 10,
    supplier_name VARCHAR(120),
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_products PRIMARY KEY (id),
    CONSTRAINT uk_products_sku UNIQUE (sku),
    CONSTRAINT chk_products_unit_price CHECK (unit_price >= 0),
    CONSTRAINT chk_products_current_stock CHECK (current_stock >= 0),
    CONSTRAINT chk_products_minimum_stock_level CHECK (minimum_stock_level >= 0)
);
