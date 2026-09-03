package com.none.erp.task.event;

import com.none.erp.shared.event.DomainEvent;
import com.none.erp.task.application.service.TaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Task-module listener for every committed domain event. The AFTER_COMMIT phase guarantees the
 * listener never observes uncommitted or rolled-back state; task capture runs in its own
 * transaction, so capture failures can never roll back the publisher.
 */
@Component
public class DomainEventTaskListener {

    private static final Logger log = LoggerFactory.getLogger(DomainEventTaskListener.class);

    private final TaskService taskService;

    public DomainEventTaskListener(TaskService taskService) {
        this.taskService = taskService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(DomainEvent event) {
        log.debug("Capturing tasks for event {} (organization {})",
                event.eventType(), event.organizationId());
        taskService.capture(event);
    }
}
