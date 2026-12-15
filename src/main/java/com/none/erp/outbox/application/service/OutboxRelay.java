package com.none.erp.outbox.application.service;

import com.none.erp.outbox.application.OutboxBackoffPolicy;
import com.none.erp.outbox.application.OutboxRelayProperties;
import com.none.erp.outbox.domain.model.OutboxEvent;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Relay worker for the transactional outbox. Periodically picks unpublished
 * events from {@code outbox_events} and publishes each one through an
 * {@link OutboxMessagePublisher}, marking it {@code PUBLISHED} on success.
 *
 * <p>On a publish failure the event is rescheduled with an exponential capped
 * backoff (see {@link OutboxBackoffPolicy}) into the transient {@code FAILED}
 * state via {@code next_attempt_at}. Once the attempt count reaches
 * {@code maxAttempts} the event is moved to the terminal {@code DEAD_LETTER}
 * state, capturing the last error and failure time for inspection and manual
 * re-drive.</p>
 *
 * <p>Delivery is at-least-once: if the relay crashes between the broker write and
 * the status update, the event is published again on the next cycle. Consumers
 * must therefore deduplicate using the {@code eventId} stream field.</p>
 *
 * <p>Rows are claimed as {@code PROCESSING} with {@code FOR UPDATE SKIP LOCKED}
 * before publishing, so multiple application instances running the relay never
 * publish the same event concurrently. Claims are released on success/failure
 * and stale claims (crashed worker) are recovered after the claim timeout.</p>
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository outboxEventRepository;
    private final OutboxMessagePublisher messagePublisher;
    private final OutboxBackoffPolicy backoffPolicy;
    private final OutboxRelayProperties properties;

    public OutboxRelay(
            OutboxEventRepository outboxEventRepository,
            OutboxMessagePublisher messagePublisher,
            OutboxBackoffPolicy backoffPolicy,
            OutboxRelayProperties properties
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.messagePublisher = messagePublisher;
        this.backoffPolicy = backoffPolicy;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${erp.outbox.relay.fixed-delay-ms:5000}")
    public void relayPendingEvents() {
        if (!properties.enabled()) {
            return;
        }
        try {
            List<OutboxEvent> events = outboxEventRepository.claimPending(
                    properties.batchSize(),
                    properties.maxAttempts(),
                    Duration.ofSeconds(properties.claimTimeoutSeconds())
            );
            for (OutboxEvent event : events) {
                relayOne(event);
            }
        } catch (RuntimeException exception) {
            // Never let a relay cycle kill the scheduler; the next cycle retries.
            log.error("Outbox relay cycle failed; will retry on the next cycle", exception);
        }
    }

    private void relayOne(OutboxEvent event) {
        try {
            messagePublisher.publish(event);
            int updated = outboxEventRepository.markPublished(event.getId());
            warnIfClaimLost(event, updated, "published");
        } catch (RuntimeException exception) {
            int attemptsAfterThisFailure = event.getRetryCount() + 1;
            if (attemptsAfterThisFailure >= properties.maxAttempts()) {
                int updated = outboxEventRepository.markDeadLetter(event.getId(), describe(exception));
                log.error(
                        "Outbox event {} ({}) moved to DEAD_LETTER after {} attempts",
                        event.getId(),
                        event.getEventType(),
                        attemptsAfterThisFailure,
                        exception
                );
                warnIfClaimLost(event, updated, "dead-letter");
            } else {
                OffsetDateTime nextAttemptAt =
                        backoffPolicy.nextAttemptAt(OffsetDateTime.now(), event.getRetryCount());
                int updated = outboxEventRepository.markRetry(event.getId(), nextAttemptAt, describe(exception));
                log.warn(
                        "Outbox event {} ({}) publication attempt {} failed; next attempt at {}",
                        event.getId(),
                        event.getEventType(),
                        attemptsAfterThisFailure,
                        nextAttemptAt,
                        exception
                );
                warnIfClaimLost(event, updated, "retry");
            }
        }
    }

    /**
     * The status writes guard on {@code status = PROCESSING} so they only settle the row
     * this worker still holds. A publish that outlives {@code claimTimeout} can have its
     * row reclaimed by the stale-PROCESSING recovery in {@code claimPending}, in which case
     * the status write matches zero rows. Delivery stays at-least-once (the row re-enters
     * the claim pool), but the recorded outcome is dropped, so surface it for observability.
     */
    private void warnIfClaimLost(OutboxEvent event, int updated, String operation) {
        if (updated == 0) {
            log.warn(
                    "Outbox event {} ({}) {} status write was not applied because the claim was no longer held; "
                            + "the row was likely reclaimed after the claim timeout and will be relayed again",
                    event.getId(),
                    event.getEventType(),
                    operation
            );
        }
    }

    private static String describe(RuntimeException exception) {
        String message = exception.getMessage();
        return exception.getClass().getName() + (message == null ? "" : ": " + message);
    }
}
