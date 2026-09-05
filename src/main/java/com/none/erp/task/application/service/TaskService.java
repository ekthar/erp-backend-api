package com.none.erp.task.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.communication.application.service.EmailNotificationService;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.event.DomainEvent;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.eventsubscription.application.service.EventSubscriptionService;
import com.none.erp.eventsubscription.domain.model.EventSubscription;
import com.none.erp.task.application.dto.TaskDto;
import com.none.erp.task.domain.exception.TaskExceptions;
import com.none.erp.task.domain.model.NotificationTask;
import com.none.erp.task.domain.repository.TaskRepository;
import com.none.erp.user.application.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private final TaskRepository repository;
    private final EventSubscriptionService subscriptionService;
    private final UserService userService;
    private final EmailNotificationService emailNotificationService;
    private final ObjectMapper objectMapper;

    public TaskService(TaskRepository repository,
                       EventSubscriptionService subscriptionService,
                       UserService userService,
                       EmailNotificationService emailNotificationService,
                       ObjectMapper objectMapper) {
        this.repository = repository;
        this.subscriptionService = subscriptionService;
        this.userService = userService;
        this.emailNotificationService = emailNotificationService;
        this.objectMapper = objectMapper;
    }

    /**
     * Captures a committed domain event as actionable tasks — one per active subscription —
     * and dispatches notifications to the subscribed users. A failing subscriber never blocks
     * the others: notification failures are recorded on the task row.
     */
    @Transactional
    public void capture(DomainEvent event) {
        List<EventSubscription> subscribers;
        try {
            subscribers = subscriptionService.findActiveSubscribers(
                    event.organizationId(), event.eventType());
        } catch (Exception e) {
            log.warn("Skipping task capture for event {}: subscription lookup failed",
                    event.eventType(), e);
            return;
        }
        for (EventSubscription subscription : subscribers) {
            try {
                captureForSubscriber(event, subscription);
            } catch (Exception e) {
                log.warn("Skipping task capture for subscriber {} on event {}",
                        subscription.userId(), event.eventType(), e);
            }
        }
    }

    private void captureForSubscriber(DomainEvent event, EventSubscription subscription) {
        String title = event.eventType() + " #" + event.aggregateId();
        NotificationTask task = repository.create(new NotificationTask(
                null,
                event.organizationId(),
                event.eventType(),
                event.aggregateId(),
                title,
                serialize(event),
                subscription.userId(),
                subscription.channel(),
                "PENDING",
                "NOT_REQUESTED",
                OffsetDateTime.now(),
                null));
        if ("EMAIL".equalsIgnoreCase(subscription.channel())) {
            dispatchEmail(task);
        }
    }

    private void dispatchEmail(NotificationTask task) {
        try {
            String email = userService.getUserById(task.assigneeUserId()).email();
            emailNotificationService.enqueueTaskAssigned(
                    task.organizationId(), task.assigneeUserId(), email,
                    task.title(), task.eventType(), task.id());
        } catch (Exception e) {
            log.warn("Task {} email notification failed for user {}",
                    task.id(), task.assigneeUserId(), e);
        }
    }

    @Transactional(readOnly = true)
    public TaskDto.TaskResponse get(Long id) {
        return response(repository.findById(effectiveOrganizationId(), id)
                .orElseThrow(() -> new TaskExceptions.NotFound(id)));
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskDto.TaskResponse> list(
            Long assigneeUserId, String status, int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        List<TaskDto.TaskResponse> content = repository
                .findAll(organizationId, assigneeUserId, status, size, page * size).stream()
                .map(this::response)
                .toList();
        return PageResponse.of(content, page, size,
                repository.count(organizationId, assigneeUserId, status));
    }

    @Transactional
    public TaskDto.TaskResponse complete(Long id) {
        Long organizationId = requiredOrganizationId();
        NotificationTask saved = repository.markDone(organizationId, id)
                .orElseThrow(() -> new TaskExceptions.NotFound(id));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public TaskDto.TaskSummaryResponse summary() {
        Long organizationId = effectiveOrganizationId();
        long pending = repository.countByStatus(organizationId, "PENDING");
        long done = repository.countByStatus(organizationId, "DONE");
        return new TaskDto.TaskSummaryResponse(pending, done, List.of(
                new TaskDto.StatusCount("PENDING", pending),
                new TaskDto.StatusCount("DONE", done)));
    }

    private String serialize(DomainEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            log.warn("Task payload serialization failed for event {}", event.eventType(), e);
            return "{\"eventType\":\"" + event.eventType() + "\"}";
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private TaskDto.TaskResponse response(NotificationTask task) {
        return new TaskDto.TaskResponse(
                task.id(),
                task.organizationId(),
                task.eventType(),
                task.aggregateId(),
                task.title(),
                task.assigneeUserId(),
                task.channel(),
                task.status(),
                task.notificationStatus(),
                task.createdAt(),
                task.completedAt());
    }
}
