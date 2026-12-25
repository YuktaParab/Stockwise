package com.stockwise.exception;

public class ProductHasMovementsException extends RuntimeException {

    public ProductHasMovementsException() {
        super("A product with inventory movement history cannot be deleted.");
    }
}
