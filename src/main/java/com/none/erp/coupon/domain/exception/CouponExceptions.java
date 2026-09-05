package com.none.erp.coupon.domain.exception;

public final class CouponExceptions {
    private CouponExceptions() {}

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) { super("Coupon not found: " + id); }
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String message) { super(message); }
    }

    public static class Conflict extends RuntimeException {
        public Conflict(String message) { super(message); }
    }
}
