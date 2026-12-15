package com.none.erp.report.domain;

/**
 * Requests bucketing over the provider's time field at a given granularity. The
 * field is optional here because each provider declares its own time-bucket
 * field; when {@code field} is null the provider default is used.
 *
 * @param field       optional whitelisted time field (defaults to provider time field)
 * @param granularity bucket granularity
 */
public record TimeBucketSpec(String field, TimeBucketGranularity granularity) {

    public TimeBucketSpec {
        if (granularity == null) {
            throw new IllegalArgumentException("Time bucket granularity must not be null");
        }
    }

    public TimeBucketSpec(TimeBucketGranularity granularity) {
        this(null, granularity);
    }
}
