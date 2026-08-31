package com.none.erp.outbox.application.service;

import com.none.erp.outbox.application.dto.OutboxDto;
import com.none.erp.outbox.domain.exception.OutboxExceptions;
import com.none.erp.outbox.domain.model.OutboxEvent;
import com.none.erp.outbox.domain.model.OutboxEventStatus;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Administrative operations over dead-lettered outbox events: listing them for the
 * current tenant and re-driving a single event back into the relay pipeline.
 */
@Service
public class OutboxAdminService {

    private static final int MAX_LIMIT = 200;

    private final OutboxEventRepository outboxEventRepository;

    public OutboxAdminService(OutboxEventRepository outboxEventRepository) {
        this.outboxEventRepository = outboxEventRepository;
    }

    @Transactional(readOnly = true)
    public List<OutboxDto.DeadLetterResponse> listDeadLettered(int limit) {
        int effectiveLimit = Math.min(Math.max(limit, 1), MAX_LIMIT);
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return outboxEventRepository.listDeadLettered(organizationId, effectiveLimit).stream()
                .map(OutboxAdminService::toResponse)
                .toList();
    }

    @Transactional
    public OutboxDto.RequeueResponse requeue(Long id) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
        int affected = outboxEventRepository.requeue(id, organizationId);
        if (affected == 0) {
            throw new OutboxExceptions.DeadLetterNotFound(id);
        }
        return new OutboxDto.RequeueResponse(id, OutboxEventStatus.PENDING.code());
    }

    private static OutboxDto.DeadLetterResponse toResponse(OutboxEvent event) {
        return new OutboxDto.DeadLetterResponse(
                event.getId(),
                event.getOrganizationId(),
                event.getAggregateType(),
                event.getAggregateId(),
                event.getEventType(),
                event.getEventVersion(),
                event.getRetryCount(),
                event.getLastError(),
                event.getOccurredAt(),
                event.getFailedAt()
        );
    }
}
