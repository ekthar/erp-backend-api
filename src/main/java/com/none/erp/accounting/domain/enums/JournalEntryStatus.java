package com.none.erp.accounting.domain.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle status for a journal entry.
 *
 * <p>This is the EPIC-B "coded status" pattern localized to the accounting module,
 * because the shared status contracts are not present on this base branch. The
 * {@link #code()} deliberately equals {@link #name()} so the strings persisted in
 * {@code journal_entries.status} ({@code DRAFT}/{@code POSTED}) stay byte-stable and
 * this enum can compose with a shared contract later without a data migration.</p>
 *
 * <p>Transition matrix:</p>
 * <ul>
 *   <li>{@code DRAFT -> POSTED} (a draft is posted to the ledger)</li>
 *   <li>{@code POSTED -> REVERSED} (a posted entry is reversed)</li>
 *   <li>{@code POSTED} and {@code REVERSED} are otherwise terminal</li>
 *   <li>{@code DRAFT -> REVERSED} is illegal (only posted entries can be reversed)</li>
 * </ul>
 *
 * <p>The legacy {@code VOID} string from the original schema comment is intentionally
 * unused by this engine; reversals use {@link #REVERSED}.</p>
 */
public enum JournalEntryStatus {
    DRAFT,
    POSTED,
    REVERSED;

    private static final Set<JournalEntryStatus> FROM_DRAFT = EnumSet.of(POSTED);
    private static final Set<JournalEntryStatus> FROM_POSTED = EnumSet.of(REVERSED);
    private static final Set<JournalEntryStatus> TERMINAL = EnumSet.noneOf(JournalEntryStatus.class);

    /** Stable persistence code; equals {@link #name()} so DB strings never drift. */
    public String code() {
        return name();
    }

    /** Parses a persisted status code, tolerating null/blank and surrounding whitespace. */
    public static JournalEntryStatus fromCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Journal entry status code must not be blank");
        }
        return valueOf(code.trim().toUpperCase(java.util.Locale.ROOT));
    }

    /** Returns whether this status may transition to {@code target}. */
    public boolean canTransitionTo(JournalEntryStatus target) {
        if (target == null) {
            return false;
        }
        return allowedTargets().contains(target);
    }

    /**
     * Validates and returns {@code target}, throwing when the transition is not permitted.
     *
     * @throws IllegalStateException when the transition is illegal
     */
    public JournalEntryStatus transitionTo(JournalEntryStatus target) {
        if (!canTransitionTo(target)) {
            throw new IllegalStateException(
                    "Illegal journal entry status transition: " + this + " -> " + target);
        }
        return target;
    }

    private Set<JournalEntryStatus> allowedTargets() {
        return switch (this) {
            case DRAFT -> FROM_DRAFT;
            case POSTED -> FROM_POSTED;
            case REVERSED -> TERMINAL;
        };
    }
}
