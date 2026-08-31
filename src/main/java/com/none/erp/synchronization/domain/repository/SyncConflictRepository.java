package com.none.erp.synchronization.domain.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for offline synchronization conflicts (sync_conflicts).
 */
public interface SyncConflictRepository {

    /** Records a new open conflict for a device's uploaded transaction. */
    void insertOpen(Long organizationId, Long deviceId, Long syncTransactionId, String entityType,
                    String localPayloadJson, String serverPayloadJson);

    List<ConflictRow> findOpenByOrganizationId(Long organizationId);

    /**
     * Resolves a conflict by applying a resolution status and payload; empty when no matching
     * conflict exists for the organization.
     */
    Optional<ConflictRow> resolve(Long id, Long organizationId, String status, String resolutionJson,
                                  Long resolvedBy, OffsetDateTime resolvedAt);

    long countOpenByOrganizationId(Long organizationId);

    /** Projection of a sync_conflicts row consumed by the synchronization service. */
    record ConflictRow(Long id, Long syncTransactionId, String entityType, Long entityId, String status,
                       String localPayloadJson, String serverPayloadJson) { }
}
