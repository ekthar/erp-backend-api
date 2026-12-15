package com.none.erp.shared.domain.status;

/**
 * Contract for a coded lifecycle status that also knows its own allowed transitions.
 * Implementations own their transition table (typically an {@code EnumSet}); the shared
 * {@link StatusTransitions} helper only evaluates {@link #canTransitionTo(Enum)}.
 *
 * @param <E> the concrete status enum type
 */
public interface TransitionableStatus<E extends Enum<E>> extends CodedStatus {

    /**
     * Whether this status may legally transition to {@code next}.
     */
    boolean canTransitionTo(E next);

    /**
     * Whether this status is terminal (no outgoing transitions).
     */
    boolean isTerminal();
}
