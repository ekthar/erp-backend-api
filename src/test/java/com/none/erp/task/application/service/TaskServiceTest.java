package com.none.erp.task.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.communication.application.service.EmailNotificationService;
import com.none.erp.sale.event.SaleCompletedEvent;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.eventsubscription.application.service.EventSubscriptionService;
import com.none.erp.eventsubscription.domain.model.EventSubscription;
import com.none.erp.task.application.dto.TaskDto;
import com.none.erp.task.domain.exception.TaskExceptions;
import com.none.erp.task.domain.model.NotificationTask;
import com.none.erp.task.domain.repository.TaskRepository;
import com.none.erp.user.application.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository repository;

    @Mock
    private EventSubscriptionService subscriptionService;

    @Mock
    private UserService userService;

    @Mock
    private EmailNotificationService emailNotificationService;

    private TaskService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new TaskService(repository, subscriptionService, userService,
                emailNotificationService,
                new ObjectMapper().registerModule(new JavaTimeModule()));
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void capturesTaskPerSubscriber() {
        SaleCompletedEvent event = saleCompletedEvent();
        EventSubscription subscription = new EventSubscription(
                1L, 42L, 7L, "SALE_COMPLETED", "IN_APP", true, OffsetDateTime.now());
        when(subscriptionService.findActiveSubscribers(42L, "SALE_COMPLETED"))
                .thenReturn(List.of(subscription));
        when(repository.create(any(NotificationTask.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.capture(event);

        verify(repository).create(any(NotificationTask.class));
        verify(emailNotificationService, never()).enqueueTaskAssigned(
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void ignoresEventsWithoutSubscribers() {
        when(subscriptionService.findActiveSubscribers(42L, "SALE_COMPLETED"))
                .thenReturn(List.of());

        service.capture(saleCompletedEvent());

        verify(repository, never()).create(any(NotificationTask.class));
    }

    @Test
    void completesPendingTask() {
        NotificationTask done = task(9L, "DONE");
        when(repository.markDone(42L, 9L)).thenReturn(Optional.of(done));

        TaskDto.TaskResponse response = service.complete(9L);

        assertThat(response.status()).isEqualTo("DONE");
    }

    @Test
    void completesMissingTaskAsNotFound() {
        when(repository.markDone(42L, 9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.complete(9L))
                .isInstanceOf(TaskExceptions.NotFound.class);
    }

    private SaleCompletedEvent saleCompletedEvent() {
        return new SaleCompletedEvent(
                100L, "S-0001", 42L, 10L, null,
                java.time.LocalDate.now(), "INR", new BigDecimal("100.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100.00"),
                List.of(), OffsetDateTime.now());
    }

    private NotificationTask task(Long id, String status) {
        return new NotificationTask(
                id, 42L, "SALE_COMPLETED", 100L, "SALE_COMPLETED #100", "{}",
                7L, "IN_APP", status, "NOT_REQUESTED", OffsetDateTime.now(),
                "DONE".equals(status) ? OffsetDateTime.now() : null);
    }
}
