package com.jvjhs.erp.purchasing.domain.exception;

public final class PurchasingExceptions {
    private PurchasingExceptions() {}

    public static class OrderNotFound extends RuntimeException {
        public OrderNotFound(Long id) { super("Purchase order not found: " + id); }
    }

    public static class ReceiptNotFound extends RuntimeException {
        public ReceiptNotFound(Long id) { super("Goods receipt not found: " + id); }
    }

    public static class InvalidOrderState extends RuntimeException {
        public InvalidOrderState(String message) { super(message); }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long orderId) { super("Purchase order approval failed because it was changed concurrently: " + orderId); }
    }

    public static class OverReceiptNotAuthorized extends RuntimeException {
        public OverReceiptNotAuthorized() {
            super("Receipt quantity exceeds the outstanding purchase-order quantity and requires purchasing:over-receipt approval");
        }
    }

    public static class ValidationFailed extends RuntimeException {
        public ValidationFailed(String message) { super(message); }
    }

    public static class DuplicateLines extends RuntimeException {
        public DuplicateLines(String message) { super(message); }
    }

    public static class InvoiceNumberExists extends RuntimeException {
        public InvoiceNumberExists(String invoiceNo) {
            super("Supplier invoice number already exists for this organization and supplier: " + invoiceNo);
        }
    }

    public static class ReferenceViolation extends RuntimeException {
        public ReferenceViolation(String message) { super(message); }
    }
}
