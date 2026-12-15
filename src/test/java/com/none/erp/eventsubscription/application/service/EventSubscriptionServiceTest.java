package com.none.erp.eventsubscription.application.service;

import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.eventsubscription.application.dto.EventSubscriptionDto;
import com.none.erp.eventsubscription.domain.exception.EventSubscriptionExceptions;
import com.none.erp.eventsubscription.domain.model.EventSubscription;
import com.none.erp.eventsubscription.domain.repository.EventSubscriptionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventSubscriptionServiceTest {

    @Mock
    private EventSubscriptionRepository repository;

    private EventSubscriptionService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new EventSubscriptionService(repository);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void subscribesToEvent() {
        when(repository.exists(42L, 7L, "SALE_COMPLETED", "EMAIL")).thenReturn(false);
        when(repository.create(any(EventSubscription.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EventSubscriptionDto.SubscriptionResponse response = service.subscribe(
                new EventSubscriptionDto.SubscribeRequest("SALE_COMPLETED", "EMAIL"));

        assertThat(response.eventType()).isEqualTo("SALE_COMPLETED");
        assertThat(response.channel()).isEqualTo("EMAIL");
        assertThat(response.userId()).isEqualTo(7L);
    }

    @Test
    void rejectsDuplicateSubscription() {
        when(repository.exists(42L, 7L, "SALE_COMPLETED", "EMAIL")).thenReturn(true);

        assertThatThrownBy(() -> service.subscribe(
                new EventSubscriptionDto.SubscribeRequest("SALE_COMPLETED", "EMAIL")))
                .isInstanceOf(EventSubscriptionExceptions.AlreadyExists.class);
    }

    @Test
    void refusesToRemoveAnotherUsersSubscription() {
        EventSubscription other = new EventSubscription(
                9L, 42L, 8L, "SALE_COMPLETED", "EMAIL", true, OffsetDateTime.now());
        when(repository.findById(42L, 9L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.unsubscribe(9L))
                .isInstanceOf(EventSubscriptionExceptions.Conflict.class);
    }
}
