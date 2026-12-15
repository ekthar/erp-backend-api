package com.none.erp.report.domain;

import java.time.OffsetDateTime;

/**
 * A persisted, user-authored report definition. Unlike the transient
 * {@link ReportDefinition} (the query shape), this is an operational record:
 * organization-scoped, shareable via {@link ReportVisibility}, audited
 * (created/updated by + timestamps) and optimistically locked via {@code version}.
 *
 * <p>The declarative shape itself is carried in {@link #definition()} and stored
 * as JSONB; every other field is a normalized column so the engine can list,
 * scope and share definitions without deserializing the payload.
 *
 * @param id             surrogate key ({@code null} before insert)
 * @param organizationId owning tenant
 * @param name           human-readable, unique within the organization
 * @param dataSource     provider logical name (denormalized from the definition for listing)
 * @param definition     the declarative query shape (serialized to JSONB)
 * @param visibility     sharing scope
 * @param scheduleCron   optional cron expression for the scheduling seam ({@code null} = unscheduled)
 * @param createdBy      user id that created the record
 * @param updatedBy      user id that last updated the record
 * @param createdAt      creation timestamp
 * @param updatedAt      last-update timestamp
 * @param version        optimistic-lock version
 */
public record SavedReportDefinition(
        Long id,
        Long organizationId,
        String name,
        String dataSource,
        ReportDefinition definition,
        ReportVisibility visibility,
        String scheduleCron,
        Long createdBy,
        Long updatedBy,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        long version
) {

    public SavedReportDefinition {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Saved report name must not be blank");
        }
        if (dataSource == null || dataSource.isBlank()) {
            throw new IllegalArgumentException("Saved report data source must not be blank");
        }
        if (definition == null) {
            throw new IllegalArgumentException("Saved report definition must not be null");
        }
        if (visibility == null) {
            visibility = ReportVisibility.PRIVATE;
        }
    }

    /** True when this definition carries a schedule for the (opt-in) scheduler seam. */
    public boolean isScheduled() {
        return scheduleCron != null && !scheduleCron.isBlank();
    }
}
