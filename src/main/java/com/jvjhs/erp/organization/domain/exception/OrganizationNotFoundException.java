package com.jvjhs.erp.organization.domain.exception;

public class OrganizationNotFoundException extends RuntimeException {
    public OrganizationNotFoundException(Long id) {
        super("Organization not found with ID: " + id);
    }

    public OrganizationNotFoundException(String code) {
        super("Organization not found with code: " + code);
    }
}