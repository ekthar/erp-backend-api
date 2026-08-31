package com.none.erp.synchronization.domain;

import java.util.Locale;

/**
 * Resolution status of an offline-sync conflict, persisted to
 * {@code sync_conflicts.status} ({@code OPEN}, {@code RESOLVED}, {@code REJECTED}).
 */
public enum SyncConflictStatus {

    OPEN,
    RESOLVED,
    REJECTED;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static SyncConflictStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Sync conflict status code must not be null");
        }
        return SyncConflictStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
