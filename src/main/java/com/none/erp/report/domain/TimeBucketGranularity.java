package com.none.erp.report.domain;

/**
 * Granularity used when bucketing a report over its provider time field via
 * {@code date_trunc}. Each value maps to the Postgres {@code date_trunc} unit.
 */
public enum TimeBucketGranularity {
    DAY("day"),
    WEEK("week"),
    MONTH("month"),
    QUARTER("quarter"),
    YEAR("year");

    private final String datePart;

    TimeBucketGranularity(String datePart) {
        this.datePart = datePart;
    }

    /** The Postgres {@code date_trunc} unit literal (a fixed constant, never client input). */
    public String datePart() {
        return datePart;
    }

    public String code() {
        return name();
    }

    public static TimeBucketGranularity fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Time bucket granularity code must not be null");
        }
        for (TimeBucketGranularity value : values()) {
            if (value.code().equalsIgnoreCase(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown time bucket granularity: " + code);
    }
}
