package com.none.erp.party.domain.exception;

public final class PartyExceptions {
    private PartyExceptions() {}

    public static class NotFound extends RuntimeException {
        public NotFound(Long id) { super("Party not found: " + id); }
    }
    public static class AlreadyExists extends RuntimeException {
        public AlreadyExists(String message) { super(message); }
    }
    public static class Conflict extends RuntimeException {
        public Conflict(String message) { super(message); }
    }
}
