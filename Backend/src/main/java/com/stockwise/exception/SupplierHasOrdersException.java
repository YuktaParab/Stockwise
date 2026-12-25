package com.stockwise.exception;

public class SupplierHasOrdersException extends RuntimeException {

    public SupplierHasOrdersException() {
        super("A supplier referenced by an existing order cannot be deleted.");
    }
}
