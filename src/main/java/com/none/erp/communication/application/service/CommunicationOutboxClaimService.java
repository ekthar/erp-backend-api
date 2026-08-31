package com.none.erp.communication.application.service;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Claims due outbox messages inside a single transaction so the row locks from
 * the FOR UPDATE SKIP LOCKED select stay held while each row is marked SENDING;
 * delivery jobs run outside any surrounding transaction.
 */
@Service
public class CommunicationOutboxClaimService {
    private final CommunicationOutboxRepository outboxRepository;

    public CommunicationOutboxClaimService(CommunicationOutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    @Transactional
    public List<CommunicationOutboxMessage> claimDue(Channel channel, int limit, OffsetDateTime now, OffsetDateTime staleBefore) {
        return outboxRepository.claimDue(channel, limit, now, staleBefore);
    }
}
