package com.none.erp.synchronization.domain;

import java.util.Locale;

/**
 * Registration status of an offline-sync device, persisted to
 * {@code sync_devices.status} ({@code ACTIVE}, {@code SUSPENDED}, {@code REVOKED}).
 */
public enum SyncDeviceStatus {

    ACTIVE,
    SUSPENDED,
    REVOKED;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static SyncDeviceStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Sync device status code must not be null");
        }
        return SyncDeviceStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
