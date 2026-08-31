package com.none.erp.communication.infrastructure.persistence.jooq;

import com.none.erp.communication.domain.model.CommunicationModels.Channel;
import com.none.erp.communication.domain.model.CommunicationModels.DeliveryStatus;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.domain.model.CommunicationOutboxMessage;
import com.none.erp.communication.domain.port.CommunicationOutboxRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Record1;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.inline;
import static org.jooq.impl.DSL.or;
import static org.jooq.impl.DSL.table;
import static org.jooq.impl.DSL.when;

@Repository
public class JooqCommunicationOutboxRepository implements CommunicationOutboxRepository {
    private final DSLContext dsl;

    public JooqCommunicationOutboxRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Long enqueue(Long organizationId,
                         Channel channel,
                         NotificationType notificationType,
                         String recipient,
                         String subject,
                         String bodyText,
                         String bodyHtml,
                         String dedupeKey,
                         OffsetDateTime createdAt) {
        Long id = dsl.insertInto(table("communication_outbox"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("channel", String.class), channel.name())
                .set(field("notification_type", String.class), notificationType.name())
                .set(field("recipient", String.class), recipient)
                .set(field("subject", String.class), subject)
                .set(field("body_text", String.class), bodyText)
                .set(field("body_html", String.class), bodyHtml)
                .set(field("dedupe_key", String.class), dedupeKey)
                .set(field("status", String.class), DeliveryStatus.PENDING.name())
                .set(field("attempt_count", Integer.class), 0)
                .set(field("next_attempt_at", OffsetDateTime.class), createdAt)
                .set(field("created_at", OffsetDateTime.class), createdAt)
                .set(field("updated_at", OffsetDateTime.class), createdAt)
                .onConflict(field("dedupe_key"))
                .doNothing()
                .returning(field("id", Long.class))
                .fetchOptional()
                .map(r -> r.get("id", Long.class))
                .orElseGet(() -> dsl.select(field("id", Long.class))
                        .from(table("communication_outbox"))
                        .where(field("dedupe_key", String.class).eq(dedupeKey))
                        .fetchOne(field("id", Long.class)));
        if (id == null) {
            throw new IllegalStateException("Communication outbox insert returned no identifier");
        }
        return id;
    }

    @Override
    @Transactional
    public List<CommunicationOutboxMessage> claimDue(Channel channel, int limit, OffsetDateTime now, OffsetDateTime staleBefore) {
        List<Record> records = dsl.selectFrom(table("communication_outbox"))
                .where(
                        field("status", String.class).in(
                                DeliveryStatus.PENDING.name(),
                                DeliveryStatus.RETRYABLE_FAILURE.name())
                                .and(field("channel", String.class).eq(channel.name()))
                                .and(or(field("next_attempt_at", OffsetDateTime.class).isNull(),
                                        field("next_attempt_at", OffsetDateTime.class).le(now)))
                                .or(field("status", String.class).eq(DeliveryStatus.SENDING.name())
                                        .and(field("channel", String.class).eq(channel.name()))
                                        .and(field("locked_at", OffsetDateTime.class).le(staleBefore)))
                )
                .orderBy(field("id", Long.class).asc())
                .limit(Math.max(1, limit))
                .forUpdate()
                .skipLocked()
                .fetch();

        List<CommunicationOutboxMessage> claimed = new ArrayList<>(records.size());
        for (Record record : records) {
            Long id = record.get("id", Long.class);
            dsl.update(table("communication_outbox"))
                    .set(field("status", String.class), DeliveryStatus.SENDING.name())
                    .set(field("locked_at", OffsetDateTime.class), now)
                    .set(field("updated_at", OffsetDateTime.class), now)
                    .where(field("id", Long.class).eq(id))
                    .execute();
            claimed.add(map(record, DeliveryStatus.SENDING, now));
        }
        return claimed;
    }

    @Override
    public void markSent(Long id, String providerMessageId, OffsetDateTime sentAt) {
        dsl.update(table("communication_outbox"))
                .set(field("status", String.class), DeliveryStatus.SENT.name())
                .set(field("provider_message_id", String.class), providerMessageId)
                .set(field("sent_at", OffsetDateTime.class), sentAt)
                .set(field("locked_at", OffsetDateTime.class), (OffsetDateTime) null)
                .set(field("updated_at", OffsetDateTime.class), sentAt)
                .where(field("id", Long.class).eq(id))
                .and(field("status", String.class).eq(DeliveryStatus.SENDING.name()))
                .execute();
    }

    @Override
    public DeliveryStatus markFailure(Long id,
                                      boolean retryable,
                                      String errorCode,
                                      String errorMessage,
                                      OffsetDateTime nextAttemptAt,
                                      int maxAttempts,
                                      OffsetDateTime updatedAt) {
        var statusExpression = retryable
                ? when(field("attempt_count", Integer.class).add(1).ge(Math.max(1, maxAttempts)),
                        inline(DeliveryStatus.PERMANENT_FAILURE.name()))
                        .otherwise(inline(DeliveryStatus.RETRYABLE_FAILURE.name()))
                : inline(DeliveryStatus.PERMANENT_FAILURE.name());
        Record1<String> updated = dsl.update(table("communication_outbox"))
                .set(field("status", String.class), statusExpression)
                .set(field("attempt_count", Integer.class), field("attempt_count", Integer.class).add(1))
                .set(field("last_error_code", String.class), errorCode)
                .set(field("last_error_message", String.class), truncate(errorMessage))
                .set(field("next_attempt_at", OffsetDateTime.class), nextAttemptAt)
                .set(field("locked_at", OffsetDateTime.class), (OffsetDateTime) null)
                .set(field("updated_at", OffsetDateTime.class), updatedAt)
                .where(field("id", Long.class).eq(id))
                .and(field("status", String.class).eq(DeliveryStatus.SENDING.name()))
                .returningResult(field("status", String.class))
                .fetchOne();
        return updated == null ? null : DeliveryStatus.valueOf(updated.value1());
    }

    @Override
    public int purgeTerminalBefore(OffsetDateTime cutoff) {
        return dsl.deleteFrom(table("communication_outbox"))
                .where(field("status", String.class).in(
                        DeliveryStatus.SENT.name(),
                        DeliveryStatus.PERMANENT_FAILURE.name()))
                .and(field("updated_at", OffsetDateTime.class).le(cutoff))
                .execute();
    }

    @Override
    public long countCreatedSince(Channel channel, String recipient, OffsetDateTime since) {
        Long count = dsl.selectCount()
                .from(table("communication_outbox"))
                .where(field("channel", String.class).eq(channel.name()))
                .and(field("recipient", String.class).eq(recipient))
                .and(field("created_at", OffsetDateTime.class).ge(since))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    private CommunicationOutboxMessage map(Record r, DeliveryStatus status, OffsetDateTime lockedAt) {        return new CommunicationOutboxMessage(
                r.get("id", Long.class),
                r.get("organization_id", Long.class),
                Channel.valueOf(r.get("channel", String.class)),
                NotificationType.valueOf(r.get("notification_type", String.class)),
                r.get("recipient", String.class),
                r.get("subject", String.class),
                r.get("body_text", String.class),
                r.get("body_html", String.class),
                r.get("dedupe_key", String.class),
                r.get("provider_message_id", String.class),
                status,
                r.get("attempt_count", Integer.class),
                r.get("next_attempt_at", OffsetDateTime.class),
                lockedAt,
                r.get("last_error_code", String.class),
                r.get("last_error_message", String.class),
                r.get("sent_at", OffsetDateTime.class),
                r.get("created_at", OffsetDateTime.class),
                r.get("updated_at", OffsetDateTime.class)
        );
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }
}
