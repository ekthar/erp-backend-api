package com.none.erp.eventsubscription.application.service;

import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.eventsubscription.application.dto.EventSubscriptionDto;
import com.none.erp.eventsubscription.domain.exception.EventSubscriptionExceptions;
import com.none.erp.eventsubscription.domain.model.EventSubscription;
import com.none.erp.eventsubscription.domain.repository.EventSubscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class EventSubscriptionService {

    private final EventSubscriptionRepository repository;

    public EventSubscriptionService(EventSubscriptionRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public EventSubscriptionDto.SubscriptionResponse subscribe(EventSubscriptionDto.SubscribeRequest request) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        String eventType = request.eventType().trim().toUpperCase(Locale.ROOT);
        String channel = request.channel().trim().toUpperCase(Locale.ROOT);
        if (repository.exists(organizationId, userId, eventType, channel)) {
            throw new EventSubscriptionExceptions.AlreadyExists(
                    "Subscription already exists for event " + eventType + " on channel " + channel);
        }
        EventSubscription saved = repository.create(new EventSubscription(
                null, organizationId, userId, eventType, channel, true, OffsetDateTime.now()));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public List<EventSubscriptionDto.SubscriptionResponse> listMine() {
        return repository.findByUser(effectiveOrganizationId(), requiredUserId()).stream()
                .map(this::response)
                .toList();
    }

    @Transactional
    public void unsubscribe(Long id) {
        Long organizationId = requiredOrganizationId();
        EventSubscription existing = repository.findById(organizationId, id)
                .orElseThrow(() -> new EventSubscriptionExceptions.NotFound(id));
        if (!existing.userId().equals(requiredUserId())) {
            throw new EventSubscriptionExceptions.Conflict("Subscriptions can only be removed by their owner");
        }
        repository.delete(organizationId, id);
    }

    @Transactional(readOnly = true)
    public List<EventSubscription> findActiveSubscribers(Long organizationId, String eventType) {
        return repository.findActiveByEvent(organizationId, eventType);
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long requiredUserId() {
        return CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("No authenticated user in context."));
    }

    private EventSubscriptionDto.SubscriptionResponse response(EventSubscription subscription) {
        return new EventSubscriptionDto.SubscriptionResponse(
                subscription.id(),
                subscription.organizationId(),
                subscription.userId(),
                subscription.eventType(),
                subscription.channel(),
                subscription.active(),
                subscription.createdAt());
    }
}
