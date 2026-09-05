package com.none.erp.outbox;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.outbox.domain.model.OutboxEvent;
import com.none.erp.outbox.domain.model.OutboxEventStatus;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression test for the no-arg jOOQ {@code returning()} defect on plain tables: the
 * relay's claim is an UPDATE whose RETURNING clause was silently dropped, so
 * {@code claimPending} returned an empty list while flipping every row to PROCESSING —
 * events were claimed forever and never published, invisible to every mocked unit test.
 * This test runs the real repository against PostgreSQL and asserts the claimed events
 * come back fully mapped.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class OutboxClaimFlowIT {

    @Autowired private OutboxEventRepository outboxEventRepository;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @Test
    void claimReturnsFullyMappedEventsAndPublishedRowsAreNotReclaimed() {
        Long aggregateId = 4242L;
        outboxEventRepository.append(1L, "SALE", aggregateId, "SALE_COMPLETED", 1,
                "{\"saleId\":4242}", OffsetDateTime.now());

        List<OutboxEvent> claimed = outboxEventRepository.claimPending(10, 8, Duration.ofSeconds(300));

        OutboxEvent event = claimed.stream()
                .filter(e -> aggregateId.equals(e.getAggregateId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "claimPending must return the claimed event fully mapped; got " + claimed.size() + " events"));
        assertThat(event.getId()).isNotNull();
        assertThat(event.getOrganizationId()).isEqualTo(1L);
        assertThat(event.getAggregateType()).isEqualTo("SALE");
        assertThat(event.getEventType()).isEqualTo("SALE_COMPLETED");
        assertThat(event.getEventVersion()).isEqualTo(1);
        assertThat(event.getPayload()).contains("4242");
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.PROCESSING.code());
        assertThat(event.getOccurredAt()).isNotNull();
        assertThat(event.getClaimedAt()).isNotNull();

        assertThat(outboxEventRepository.markPublished(event.getId())).isEqualTo(1);

        // A published row is terminal for the relay: a fresh claim must not return it.
        List<OutboxEvent> reclaimed = outboxEventRepository.claimPending(10, 8, Duration.ofSeconds(300));
        assertThat(reclaimed.stream().noneMatch(e -> e.getId().equals(event.getId()))).isTrue();
    }

    @Test
    void failedEventIsReleasedForRetryAndClaimedAgainAfterBackoff() {
        Long aggregateId = 4343L;
        outboxEventRepository.append(1L, "SALE", aggregateId, "SALE_COMPLETED", 1,
                "{\"saleId\":4343}", OffsetDateTime.now());

        List<OutboxEvent> claimed = outboxEventRepository.claimPending(10, 8, Duration.ofSeconds(300));
        OutboxEvent event = claimed.stream()
                .filter(e -> aggregateId.equals(e.getAggregateId()))
                .findFirst()
                .orElseThrow();

        OffsetDateTime nextAttempt = OffsetDateTime.now().minusSeconds(1);
        assertThat(outboxEventRepository.markRetry(event.getId(), nextAttempt, "redis down")).isEqualTo(1);

        // The backoff window has already elapsed, so the FAILED row is immediately eligible.
        List<OutboxEvent> reclaimed = outboxEventRepository.claimPending(10, 8, Duration.ofSeconds(300));
        assertThat(reclaimed.stream().anyMatch(e -> e.getId().equals(event.getId()))).isTrue();
        OutboxEvent reclaimedEvent = reclaimed.stream()
                .filter(e -> e.getId().equals(event.getId())).findFirst().orElseThrow();
        assertThat(reclaimedEvent.getRetryCount()).isEqualTo(1);
        assertThat(reclaimedEvent.getLastError()).isEqualTo("redis down");
    }
}
