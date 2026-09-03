package com.none.erp.subscription.application.service;

import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.subscription.application.dto.SubscriptionDto;
import com.none.erp.subscription.domain.exception.SubscriptionExceptions;
import com.none.erp.subscription.domain.model.EventSubscription;
import com.none.erp.subscription.domain.repository.EventSubscriptionRepository;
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
class SubscriptionServiceTest {

    @Mock
    private EventSubscriptionRepository repository;

    private SubscriptionService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new SubscriptionService(repository);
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

        SubscriptionDto.SubscriptionResponse response = service.subscribe(
                new SubscriptionDto.SubscribeRequest("SALE_COMPLETED", "EMAIL"));

        assertThat(response.eventType()).isEqualTo("SALE_COMPLETED");
        assertThat(response.channel()).isEqualTo("EMAIL");
        assertThat(response.userId()).isEqualTo(7L);
    }

    @Test
    void rejectsDuplicateSubscription() {
        when(repository.exists(42L, 7L, "SALE_COMPLETED", "EMAIL")).thenReturn(true);

        assertThatThrownBy(() -> service.subscribe(
                new SubscriptionDto.SubscribeRequest("SALE_COMPLETED", "EMAIL")))
                .isInstanceOf(SubscriptionExceptions.AlreadyExists.class);
    }

    @Test
    void refusesToRemoveAnotherUsersSubscription() {
        EventSubscription other = new EventSubscription(
                9L, 42L, 8L, "SALE_COMPLETED", "EMAIL", true, OffsetDateTime.now());
        when(repository.findById(42L, 9L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.unsubscribe(9L))
                .isInstanceOf(SubscriptionExceptions.Conflict.class);
    }
}
