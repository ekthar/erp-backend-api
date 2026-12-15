package com.none.erp.synchronization.application.service;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.synchronization.application.dto.SynchronizationDto;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises the offline-sync upload path against a real PostgreSQL database, so the idempotency and
 * sequence-conflict behaviour is verified against the actual unique constraints and JSONB columns
 * rather than mocked jOOQ. These are exactly the guarantees a POS relies on when it retries an
 * upload over a flaky link.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class SynchronizationIntegrationTest {

    private static final String DEVICE_PREFIX = "CI-SYNC-";

    @Autowired private SynchronizationService synchronizationService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long organizationId;
    private Long deviceId;
    private String deviceCode;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @BeforeEach
    void registerDevice() {
        List<Long> orgs = jdbcTemplate.queryForList("SELECT id FROM organizations ORDER BY id LIMIT 1", Long.class);
        List<Long> users = jdbcTemplate.queryForList("SELECT id FROM users ORDER BY id LIMIT 1", Long.class);
        Assumptions.assumeTrue(!orgs.isEmpty() && !users.isEmpty(), "Seeded org and user required");
        organizationId = orgs.getFirst();
        CurrentUserContext.set(users.getFirst(), organizationId, List.of("ORG_ADMIN"));

        deviceCode = DEVICE_PREFIX + UUID.randomUUID().toString().substring(0, 8);
        deviceId = synchronizationService.registerDevice(
                new SynchronizationDto.RegisterDeviceRequest(deviceCode, null, null, "1.0.0")).id();
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM sync_conflicts WHERE device_id = ?", deviceId);
        jdbcTemplate.update("DELETE FROM sync_transactions WHERE device_id = ?", deviceId);
        jdbcTemplate.update("DELETE FROM sync_checkpoints WHERE device_id = ?", deviceId);
        jdbcTemplate.update("DELETE FROM sync_devices WHERE id = ?", deviceId);
        CurrentUserContext.clear();
    }

    @Test
    void replayingTheSameUploadReturnsTheOriginalTransaction() {
        String key = "idem-" + UUID.randomUUID();
        var request = new SynchronizationDto.UploadTransactionRequest(
                deviceId, 1L, key, "SALE", Map.of("total", 100));

        var first = synchronizationService.upload(request);
        var replay = synchronizationService.upload(request);

        assertThat(replay.transactionId()).isEqualTo(first.transactionId());
        Integer rows = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM sync_transactions WHERE device_id = ? AND client_sequence = 1",
                Integer.class, deviceId);
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void sameSequenceWithDifferentPayloadIsFlaggedAsConflict() {
        synchronizationService.upload(new SynchronizationDto.UploadTransactionRequest(
                deviceId, 2L, "idem-" + UUID.randomUUID(), "SALE", Map.of("total", 100)));

        var mismatch = synchronizationService.upload(new SynchronizationDto.UploadTransactionRequest(
                deviceId, 2L, "idem-" + UUID.randomUUID(), "SALE", Map.of("total", 250)));

        assertThat(mismatch.state()).isEqualTo("CONFLICT");
        assertThat(mismatch.errorCode()).isEqualTo("SEQUENCE_PAYLOAD_MISMATCH");
        assertThat(synchronizationService.conflicts()).isNotEmpty();
    }
}
