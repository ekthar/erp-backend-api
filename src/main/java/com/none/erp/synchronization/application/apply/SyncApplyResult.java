package com.none.erp.synchronization.application.apply;

import java.util.Map;

/**
 * Outcome of applying one queued transaction. An applier reports success with a response payload
 * that is stored and later replayed to the device, or a failure with a stable error code. A failure
 * marked retryable is returned to PENDING for a later sweep; a non-retryable failure is terminal.
 */
public record SyncApplyResult(Status status, Map<String, Object> response, String errorCode) {

    public enum Status {
        APPLIED,
        RETRYABLE_FAILURE,
        PERMANENT_FAILURE
    }

    public static SyncApplyResult applied(Map<String, Object> response) {
        return new SyncApplyResult(Status.APPLIED, response == null ? Map.of() : response, null);
    }

    public static SyncApplyResult retryable(String errorCode) {
        return new SyncApplyResult(Status.RETRYABLE_FAILURE, Map.of(), errorCode);
    }

    public static SyncApplyResult permanent(String errorCode) {
        return new SyncApplyResult(Status.PERMANENT_FAILURE, Map.of(), errorCode);
    }
}
