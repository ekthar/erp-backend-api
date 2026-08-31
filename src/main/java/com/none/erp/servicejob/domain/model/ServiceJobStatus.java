package com.none.erp.servicejob.domain.model;

import java.util.Locale;

/**
 * Lifecycle status for a service job; carries the full schema vocabulary of
 * {@code service_jobs.status}. The API status gate accepts a subset, enforced
 * by the service. The name is persisted as-is.
 */
public enum ServiceJobStatus {

    OPEN,
    IN_PROGRESS,
    READY,
    CLOSED,
    CANCELLED,
    RECEIVED,
    DIAGNOSING,
    DELIVERED;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static ServiceJobStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Service job status code must not be null");
        }
        return ServiceJobStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
