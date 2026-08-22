package com.ruledbooks.erp.pricing.domain.exception;

public final class PricingExceptions {
    private PricingExceptions() {}
    public static class NotFound extends RuntimeException { public NotFound(String type, Long id) { super(type + " not found: " + id); } }
    public static class Conflict extends RuntimeException { public Conflict(String message) { super(message); } }
    public static class VersionConflict extends RuntimeException { public VersionConflict(Long id) { super("Pricing record was changed by another user: " + id); } }
}
