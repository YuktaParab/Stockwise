package com.stockwise.exception;

public class DuplicateSkuException extends RuntimeException {

    public DuplicateSkuException() {
        super("A product with this SKU already exists.");
    }
}
