package com.ruledbooks.erp.unit.domain.exception;

public class UnitVersionConflictException extends RuntimeException {

    public UnitVersionConflictException(Long id) {
        super("Unit was modified by another request; reload it and try again (id: " + id + ")");
    }
}
