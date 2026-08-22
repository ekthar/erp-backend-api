package com.ruledbooks.erp.sale.domain.exception;

public final class SaleExceptions {
    private SaleExceptions() {}

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) { super("Sale not found: " + id); }
    }

    public static class InvalidState extends RuntimeException {
        public InvalidState(Long id, String status) { super("Sale " + id + " is not in a valid state: " + status); }
    }

    public static class Conflict extends RuntimeException {
        public Conflict(String message) { super(message); }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) { super("Sale was changed by another request: " + id); }
    }

    public static class InvalidLine extends RuntimeException {
        public InvalidLine(String message) { super(message); }
    }

    public static class PaymentFailed extends RuntimeException {
        public PaymentFailed(String message) { super(message); }
    }

    public static class StalePrice extends RuntimeException {
        public StalePrice(Long productId, java.math.BigDecimal draftPrice, java.math.BigDecimal currentPrice) {
            super("Selling price is outdated for product " + productId + ": draft=" + draftPrice + ", current=" + currentPrice);
        }
    }

    public static class SessionNotFound extends RuntimeException {
        public SessionNotFound(Long id) { super("Register session not found: " + id); }
    }

    public static class SessionClosed extends RuntimeException {
        public SessionClosed(Long id) { super("Register session is not open: " + id); }
    }
}
