package com.ruledbooks.erp.unit.domain.exception;

public class UnitAlreadyExistsException extends RuntimeException {

    public UnitAlreadyExistsException(String code) {
        super("Unit code already exists in this organization: " + code);
    }
}
