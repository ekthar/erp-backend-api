package com.jvjhs.erp.tax.domain.exception;

public final class TaxExceptions {
    private TaxExceptions() {}

    public static class RegistrationNotFound extends RuntimeException {
        public RegistrationNotFound(Long id) { super("GST registration not found: " + id); }
        public RegistrationNotFound(String message) { super(message); }
    }

    public static class CategoryNotFound extends RuntimeException {
        public CategoryNotFound(Long id) { super("Tax category not found: " + id); }
    }

    public static class DocumentNotFound extends RuntimeException {
        public DocumentNotFound(Long id) { super("Tax document not found: " + id); }
    }

    public static class DocumentAlreadyExists extends RuntimeException {
        public DocumentAlreadyExists(Long saleId) { super("A tax document already exists for sale " + saleId); }
    }

    public static class InvalidDocumentState extends RuntimeException {
        public InvalidDocumentState(String message) { super(message); }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(String entity) { super(entity + " was not found or version changed"); }
    }

    public static class RateOverlap extends RuntimeException {
        public RateOverlap() { super("Tax rate validity overlaps an existing rate"); }
    }

    public static class DuplicateCode extends RuntimeException {
        public DuplicateCode(String entity, String code) { super(entity + " code already exists: " + code); }
    }

    public static class ValidationFailed extends RuntimeException {
        public ValidationFailed(String message) { super(message); }
    }

    public static class ProviderNotConfigured extends RuntimeException {
        public ProviderNotConfigured() { super("No e-invoice provider is configured"); }
    }

    public static class SubmissionExists extends RuntimeException {
        public SubmissionExists(String idempotencyKey) { super("Submission already exists for key: " + idempotencyKey); }
    }
}
