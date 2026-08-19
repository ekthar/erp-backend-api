package com.ruledbooks.erp.product.domain.exception;

public class ProductVersionConflictException extends RuntimeException {

    public ProductVersionConflictException(Long id) {
        super("Product was modified by another request; reload it and try again (id: " + id + ")");
    }
}