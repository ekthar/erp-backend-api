package com.ruledbooks.erp.organization.domain.exception;

public class OrganizationAlreadyExistsException extends RuntimeException {
    public OrganizationAlreadyExistsException(String code) {
        super("Organization code already exists: " + code);
    }
}