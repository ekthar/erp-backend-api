package com.jvjhs.erp.shared.infrastructure.exception;

public class MissingOrganizationContextException extends RuntimeException {

    public MissingOrganizationContextException() {
        super("Authenticated organization context is required");
    }
}