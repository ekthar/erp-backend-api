package com.none.erp.synchronization.infrastructure.persistence.jooq;

import com.none.erp.synchronization.domain.SyncDeviceStatus;
import com.none.erp.synchronization.domain.repository.SyncDeviceRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSyncDeviceRepository implements SyncDeviceRepository {

    private static final Logger LOGGER = LoggerFactory.getLogger(JooqSyncDeviceRepository.class);

    private final DSLContext dsl;

    public JooqSyncDeviceRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<DeviceRow> findById(Long deviceId) {
        return Optional.ofNullable(dsl.select().from(table("sync_devices"))
                .where(field("id", Long.class).eq(deviceId))
                .fetchOne())
                .map(this::device);
    }

    @Override
    public Optional<DeviceRow> findByOrganizationIdAndDeviceCode(Long organizationId, String deviceCode) {
        return Optional.ofNullable(dsl.select().from(table("sync_devices"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("device_code", String.class).eq(deviceCode))
                .fetchOne())
                .map(this::device);
    }

    @Override
    public Optional<DeviceRow> register(Long organizationId, String deviceCode, Long storeId, Long registerId,
                                        String softwareVersion) {
        Record row = null;
        try {
            // returning() on a plain table renders no RETURNING clause (empty table.fields());
            // return the generated id and reload the row (fallback below still guards).
            Record idRow = dsl.insertInto(table("sync_devices"))
                    .set(field("organization_id", Long.class), organizationId)
                    .set(field("device_code", String.class), deviceCode)
                    .set(field("store_id", Long.class), storeId)
                    .set(field("register_id", Long.class), registerId)
                    .set(field("software_version", String.class), softwareVersion)
                    .set(field("device_type", String.class), "POS_TERMINAL")
                    .returning(field("id", Long.class)).fetchOne();
            if (idRow != null) {
                row = dsl.select().from(table("sync_devices"))
                        .where(field("id", Long.class).eq(idRow.get(field("id", Long.class))))
                        .fetchOne();
            }
        } catch (Exception e) {
            LOGGER.debug("sync_devices insert RETURNING failed; falling back to select by device_code", e);
        }
        if (row == null) {
            row = dsl.select().from(table("sync_devices"))
                    .where(field("organization_id", Long.class).eq(organizationId))
                    .and(field("device_code", String.class).eq(deviceCode)).fetchOne();
        }
        return Optional.ofNullable(row).map(this::device);
    }

    @Override
    public Optional<DeviceRow> reRegister(Long deviceId, Long storeId, Long registerId, String softwareVersion) {
        Record row = null;
        try {
            Record idRow = dsl.update(table("sync_devices"))
                    .set(field("store_id", Long.class), storeId)
                    .set(field("register_id", Long.class), registerId)
                    .set(field("software_version", String.class), softwareVersion)
                    .set(field("device_type", String.class), "POS_TERMINAL")
                    .set(field("status", String.class), SyncDeviceStatus.ACTIVE.code())
                    .set(field("updated_at"), OffsetDateTime.now())
                    .where(field("id", Long.class).eq(deviceId)).returning(field("id", Long.class)).fetchOne();
            if (idRow != null) {
                row = dsl.select().from(table("sync_devices"))
                        .where(field("id", Long.class).eq(idRow.get(field("id", Long.class))))
                        .fetchOne();
            }
        } catch (Exception e) {
            LOGGER.debug("sync_devices update RETURNING failed; falling back to execute + select by id", e);
        }
        if (row == null) {
            dsl.update(table("sync_devices"))
                    .set(field("store_id", Long.class), storeId)
                    .set(field("register_id", Long.class), registerId)
                    .set(field("software_version", String.class), softwareVersion)
                    .set(field("device_type", String.class), "POS_TERMINAL")
                    .set(field("status", String.class), SyncDeviceStatus.ACTIVE.code())
                    .set(field("updated_at"), OffsetDateTime.now())
                    .where(field("id", Long.class).eq(deviceId)).execute();
            row = dsl.select().from(table("sync_devices"))
                    .where(field("id", Long.class).eq(deviceId)).fetchOne();
        }
        return Optional.ofNullable(row).map(this::device);
    }

    @Override
    public boolean existsActive(Long deviceId, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("sync_devices"))
                .where(field("id", Long.class).eq(deviceId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq(SyncDeviceStatus.ACTIVE.code())));
    }

    @Override
    public long countActiveByOrganizationId(Long organizationId) {
        return dsl.fetchCount(table("sync_devices"),
                field("organization_id", Long.class).eq(organizationId)
                        .and(field("status", String.class).eq(SyncDeviceStatus.ACTIVE.code())));
    }

    private DeviceRow device(Record row) {
        return new DeviceRow(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get("device_code", String.class), row.get("store_id", Long.class),
                row.get("register_id", Long.class), row.get("software_version", String.class),
                row.get("status", String.class), row.get("last_sync_at", OffsetDateTime.class));
    }
}
