CREATE TABLE inventory_movements (
    id BIGINT NOT NULL AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    movement_type VARCHAR(3) NOT NULL,
    quantity INT NOT NULL,
    reason VARCHAR(20) NOT NULL,
    notes VARCHAR(1000),
    stock_before INT NOT NULL,
    stock_after INT NOT NULL,
    performed_by BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_inventory_movements PRIMARY KEY (id),
    CONSTRAINT fk_inventory_movements_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_inventory_movements_user FOREIGN KEY (performed_by) REFERENCES app_users (id),
    CONSTRAINT chk_inventory_movements_type CHECK (movement_type IN ('IN', 'OUT')),
    CONSTRAINT chk_inventory_movements_quantity CHECK (quantity > 0),
    CONSTRAINT chk_inventory_movements_reason CHECK (
        reason IN ('PURCHASE', 'RETURN', 'CORRECTION', 'SALE', 'DAMAGE', 'EXPIRED')
    ),
    CONSTRAINT chk_inventory_movements_stock_before CHECK (stock_before >= 0),
    CONSTRAINT chk_inventory_movements_stock_after CHECK (stock_after >= 0)
);

CREATE INDEX ix_inventory_movements_product_created_at
    ON inventory_movements (product_id, created_at, id);

CREATE INDEX ix_inventory_movements_created_at
    ON inventory_movements (created_at, id);
