package com.jvjhs.erp.product.domain.exception;

public class ProductAlreadyExistsException extends RuntimeException {

    public ProductAlreadyExistsException(String sku) {
        super("Product with SKU already exists: " + sku);
    }
}
