package com.ruledbooks.erp.brand.domain.exception;

public final class BrandExceptions {

    private BrandExceptions() {
    }

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String name) {
            super("Brand name already exists in this organization: " + name);
        }
    }

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) {
            super("Brand not found with ID: " + id);
        }
    }

    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) {
            super("Brand was modified by another request; reload it and try again (id: " + id + ")");
        }
    }
}