package com.none.erp.outbox.domain.model;

import java.util.Set;

/**
 * Lifecycle status of a transactional outbox event. The relay walks an event
 * through this state machine as it attempts publication.
 *
 * <p>The string {@link #code()} is intentionally equal to {@link #name()} so the
 * values persisted in {@code outbox_events.status} stay byte-for-byte stable with
 * the codes seeded by the V1 schema ({@code PENDING}, {@code PROCESSING},
 * {@code PUBLISHED}, {@code FAILED}) and existing production rows remain valid.
 * {@code DEAD_LETTER} is a new terminal state introduced by the dead-letter
 * hardening work.</p>
 *
 * <p>Transitions are enforced through {@link #canTransitionTo(OutboxEventStatus)}:</p>
 * <ul>
 *   <li>{@code PENDING -> PROCESSING} (claimed by the relay)</li>
 *   <li>{@code PROCESSING -> PUBLISHED} (published successfully)</li>
 *   <li>{@code PROCESSING -> PENDING} (transient retry, claim released)</li>
 *   <li>{@code PROCESSING -> FAILED} (transient failure with backoff)</li>
 *   <li>{@code PROCESSING -> DEAD_LETTER} (attempts exhausted)</li>
 *   <li>{@code FAILED -> PENDING} (retry window elapsed, reclaimed)</li>
 *   <li>{@code FAILED -> PROCESSING} (reclaimed directly by the relay)</li>
 *   <li>{@code FAILED -> DEAD_LETTER} (attempts exhausted)</li>
 *   <li>{@code DEAD_LETTER -> PENDING} (administrative re-drive)</li>
 * </ul>
 *
 * <p>{@code PUBLISHED} is terminal. {@code DEAD_LETTER} is terminal for the relay
 * and may only leave the state through an explicit administrative re-drive.</p>
 */
public enum OutboxEventStatus {

    PENDING,
    PROCESSING,
    PUBLISHED,
    FAILED,
    DEAD_LETTER;

    private static final Set<OutboxEventStatus> FROM_PENDING = Set.of(PROCESSING);
    private static final Set<OutboxEventStatus> FROM_PROCESSING = Set.of(PUBLISHED, PENDING, FAILED, DEAD_LETTER);
    private static final Set<OutboxEventStatus> FROM_FAILED = Set.of(PENDING, PROCESSING, DEAD_LETTER);
    private static final Set<OutboxEventStatus> FROM_DEAD_LETTER = Set.of(PENDING);
    private static final Set<OutboxEventStatus> TERMINAL = Set.of();

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /** Whether this status may transition to {@code target}. */
    public boolean canTransitionTo(OutboxEventStatus target) {
        if (target == null) {
            return false;
        }
        return switch (this) {
            case PENDING -> FROM_PENDING.contains(target);
            case PROCESSING -> FROM_PROCESSING.contains(target);
            case FAILED -> FROM_FAILED.contains(target);
            case DEAD_LETTER -> FROM_DEAD_LETTER.contains(target);
            case PUBLISHED -> TERMINAL.contains(target);
        };
    }

    /**
     * Resolves a persisted status code to its enum value. Tolerant of legacy rows
     * that carry the historical {@code FAILED} code, and of surrounding whitespace.
     *
     * @throws IllegalArgumentException when the code does not map to a known status
     */
    public static OutboxEventStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Outbox status code must not be null");
        }
        String normalized = code.trim();
        for (OutboxEventStatus status : values()) {
            if (status.code().equals(normalized)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown outbox status code: " + code);
    }
}
