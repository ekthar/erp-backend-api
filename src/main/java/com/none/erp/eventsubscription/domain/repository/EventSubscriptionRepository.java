package com.none.erp.eventsubscription.domain.repository;

import com.none.erp.eventsubscription.domain.model.EventSubscription;

import java.util.List;
import java.util.Optional;

public interface EventSubscriptionRepository {

    EventSubscription create(EventSubscription subscription);

    Optional<EventSubscription> findById(Long organizationId, Long id);

    List<EventSubscription> findByUser(Long organizationId, Long userId);

    List<EventSubscription> findActiveByEvent(Long organizationId, String eventType);

    boolean exists(Long organizationId, Long userId, String eventType, String channel);

    boolean delete(Long organizationId, Long id);
}
