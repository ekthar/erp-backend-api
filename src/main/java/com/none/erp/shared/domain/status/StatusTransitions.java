package com.none.erp.shared.domain.status;

import java.util.function.Supplier;

/**
 * Tiny reusable helper that removes the repeated
 * {@code if (!current.canTransitionTo(next)) throw ...} boilerplate from services.
 *
 * <p>It deliberately does NOT own any transition table. Each lifecycle enum keeps its
 * own allowed-set and its own {@code canTransitionTo(next)} method; this helper only
 * evaluates that predicate and raises the module's own state exception on an illegal
 * transition, so the existing HTTP status mapping is preserved.
 */
public final class StatusTransitions {

    private StatusTransitions() {
    }

    /**
     * Enforces that {@code current} may legally transition to {@code next}.
     *
     * @param current   the current status (state machine owns the rule)
     * @param next      the requested target status
     * @param onIllegal supplier of the module's own state exception, thrown when the
     *                  transition is not allowed
     * @param <E>       a coded lifecycle enum that can evaluate its own transitions
     */
    public static <E extends Enum<E> & TransitionableStatus<E>> void require(
            E current, E next, Supplier<? extends RuntimeException> onIllegal) {
        if (current == null || !current.canTransitionTo(next)) {
            throw onIllegal.get();
        }
    }
}
