package com.ruledbooks.erp.loyalty.domain.exception;

public final class LoyaltyExceptions {
    private LoyaltyExceptions() {}
    public static class NotFound extends RuntimeException { public NotFound(String type, Long id) { super(type + " not found: " + id); } }
    public static class Conflict extends RuntimeException { public Conflict(String message) { super(message); } }
}
