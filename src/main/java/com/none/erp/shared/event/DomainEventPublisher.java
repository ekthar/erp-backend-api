package com.none.erp.shared.event;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Thin, reusable wrapper over Spring's {@link ApplicationEventPublisher} for publishing
 * in-process {@link DomainEvent}s.
 *
 * <p>Centralising publication here keeps producers decoupled from the Spring API, gives every
 * module a single uniform way to emit events, and makes services trivial to unit test by mocking
 * this component instead of the framework type.</p>
 */
@Component
public class DomainEventPublisher {

    private final ApplicationEventPublisher delegate;

    public DomainEventPublisher(ApplicationEventPublisher delegate) {
        this.delegate = delegate;
    }

    /**
     * Publish a domain event to any registered in-process listeners.
     *
     * @param event the event to publish; must not be {@code null}.
     */
    public void publish(DomainEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("Domain event must not be null");
        }
        delegate.publishEvent(event);
    }
}
