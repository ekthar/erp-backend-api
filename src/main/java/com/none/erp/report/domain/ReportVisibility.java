package com.none.erp.report.domain;

import java.util.Set;

/**
 * Lifecycle for a saved report definition's sharing scope. Modelled as a
 * report-owned enum with a transition matrix (rather than importing a shared
 * status contract that is not present on this base) so the persistence feature
 * (FEAT-G-002) can enforce legal visibility changes.
 *
 * <ul>
 *   <li>{@link #PRIVATE} - visible only to its owner.</li>
 *   <li>{@link #ORG_SHARED} - visible to the whole organization.</li>
 *   <li>{@link #ARCHIVED} - retired; no longer selectable but retained.</li>
 * </ul>
 */
public enum ReportVisibility {
    PRIVATE,
    ORG_SHARED,
    ARCHIVED;

    private static final Set<ReportVisibility> FROM_PRIVATE = Set.of(ORG_SHARED, ARCHIVED);
    private static final Set<ReportVisibility> FROM_ORG_SHARED = Set.of(PRIVATE, ARCHIVED);
    private static final Set<ReportVisibility> FROM_ARCHIVED = Set.of(PRIVATE);

    public String code() {
        return name();
    }

    public boolean canTransitionTo(ReportVisibility target) {
        if (target == null || target == this) {
            return false;
        }
        return switch (this) {
            case PRIVATE -> FROM_PRIVATE.contains(target);
            case ORG_SHARED -> FROM_ORG_SHARED.contains(target);
            case ARCHIVED -> FROM_ARCHIVED.contains(target);
        };
    }

    public static ReportVisibility fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Report visibility code must not be null");
        }
        for (ReportVisibility value : values()) {
            if (value.code().equalsIgnoreCase(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown report visibility: " + code);
    }
}
