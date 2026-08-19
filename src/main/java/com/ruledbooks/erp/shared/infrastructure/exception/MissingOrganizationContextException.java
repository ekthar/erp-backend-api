package com.ruledbooks.erp.shared.infrastructure.exception;

public class MissingOrganizationContextException extends RuntimeException {

    public MissingOrganizationContextException() {
        super("Authenticated organization context is required");
    }
}