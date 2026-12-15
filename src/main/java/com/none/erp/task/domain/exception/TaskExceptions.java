package com.none.erp.task.domain.exception;

public final class TaskExceptions {
    private TaskExceptions() {}

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) { super("Task not found: " + id); }
    }
    public static class Conflict extends RuntimeException {
        public Conflict(String message) { super(message); }
    }
}
