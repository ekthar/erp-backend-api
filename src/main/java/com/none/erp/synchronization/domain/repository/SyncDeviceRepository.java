package com.none.erp.synchronization.domain.repository;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Persistence port for POS devices registered for offline synchronization.
 */
public interface SyncDeviceRepository {

    Optional<DeviceRow> findById(Long deviceId);

    Optional<DeviceRow> findByOrganizationIdAndDeviceCode(Long organizationId, String deviceCode);

    /**
     * Registers a new device. Falls back to a lookup by organization and device code when the
     * insert's RETURNING clause is unavailable; empty when no row could be confirmed.
     */
    Optional<DeviceRow> register(Long organizationId, String deviceCode, Long storeId, Long registerId,
                                 String softwareVersion);

    /**
     * Re-registers an existing device by updating its binding. Falls back to execute plus a lookup
     * by id when the update's RETURNING clause is unavailable; empty when no row could be confirmed.
     */
    Optional<DeviceRow> reRegister(Long deviceId, Long storeId, Long registerId, String softwareVersion);

    boolean existsActive(Long deviceId, Long organizationId);

    long countActiveByOrganizationId(Long organizationId);

    /** Projection of a sync_devices row consumed by the synchronization service. */
    record DeviceRow(Long id, Long organizationId, String deviceCode, Long storeId, Long registerId,
                     String softwareVersion, String status, OffsetDateTime lastSyncAt) { }
}
