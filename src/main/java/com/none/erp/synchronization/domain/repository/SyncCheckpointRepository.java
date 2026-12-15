package com.none.erp.synchronization.domain.repository;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Persistence port for the per-device synchronization checkpoint. The checkpoint tracks the
 * highest sequence a device has uploaded; upserts advance it monotonically so a replayed or
 * out-of-order request never moves the durable progress marker backwards.
 */
public interface SyncCheckpointRepository {

    /**
     * Inserts or advances the checkpoint for a device, returning the stored marker. Empty when the
     * upsert produced no readable row.
     */
    Optional<CheckpointRow> upsert(Long organizationId, Long deviceId, Long lastUploadedSequence);

    /** Projection of the durable checkpoint marker after an upsert. */
    record CheckpointRow(Long lastUploadedSequence, OffsetDateTime lastDownloadedAt) { }
}
