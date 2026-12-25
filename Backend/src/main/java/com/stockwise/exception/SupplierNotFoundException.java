package com.stockwise.exception;

public class SupplierNotFoundException extends RuntimeException {

    public SupplierNotFoundException(Long id) {
        super("Supplier with ID " + id + " was not found.");
    }
}
