package com.ruledbooks.erp.category.domain.exception;

public final class CategoryExceptions {
    private CategoryExceptions() {}

    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String code) { super("Category code already exists in this organization: " + code); }
    }
    public static class NotFound extends RuntimeException {
        public NotFound(Long id) { super("Category not found with ID: " + id); }
    }
    public static class VersionConflict extends RuntimeException {
        public VersionConflict(Long id) { super("Category was modified by another request; reload it and try again (id: " + id + ")"); }
    }
    public static class InvalidParent extends RuntimeException {
        public InvalidParent(Long id) { super("Category parent does not belong to this organization: " + id); }
    }
    public static class SelfParent extends RuntimeException {
        public SelfParent() { super("A category cannot be its own parent"); }
    }
    public static class Cycle extends RuntimeException {
        public Cycle() { super("A category cannot be a parent of its own ancestor"); }
    }
}
