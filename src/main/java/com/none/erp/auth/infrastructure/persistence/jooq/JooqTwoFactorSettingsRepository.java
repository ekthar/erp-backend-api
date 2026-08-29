package com.none.erp.auth.infrastructure.persistence.jooq;

import com.none.erp.auth.domain.model.TwoFactorSettings;
import com.none.erp.auth.domain.model.TwoFactorSettings.DeliveryChannel;
import com.none.erp.auth.domain.repository.TwoFactorSettingsRepository;
import org.jooq.DSLContext;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqTwoFactorSettingsRepository implements TwoFactorSettingsRepository {

    private final DSLContext dsl;

    public JooqTwoFactorSettingsRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<TwoFactorSettings> findByUserIdAndOrganizationId(Long userId, Long organizationId) {
        return dsl.selectFrom(table("two_factor_settings"))
                .where(field("user_id", Long.class).eq(userId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional()
                .map(r -> new TwoFactorSettings(
                        r.get("id", Long.class),
                        r.get("user_id", Long.class),
                        r.get("organization_id", Long.class),
                        r.get("enabled", Boolean.class),
                        DeliveryChannel.valueOf(r.get("delivery_channel", String.class)),
                        r.get("created_at", OffsetDateTime.class),
                        r.get("updated_at", OffsetDateTime.class),
                        r.get("version", Long.class)
                ));
    }

    @Override
    public TwoFactorSettings save(TwoFactorSettings settings) {
        if (settings.getId() == null) {
            Long generatedId = dsl.insertInto(table("two_factor_settings"))
                    .set(field("user_id"), settings.getUserId())
                    .set(field("organization_id"), settings.getOrganizationId())
                    .set(field("enabled"), settings.isEnabled())
                    .set(field("delivery_channel"), settings.getDeliveryChannel().name())
                    .set(field("created_at"), settings.getCreatedAt())
                    .set(field("updated_at"), settings.getUpdatedAt())
                    .set(field("version"), 0L)
                    .returning(field("id", Long.class))
                    .fetchOptional()
                    .orElseThrow(() -> new IllegalStateException("Two-factor settings insert did not return the generated id"))
                    .get("id", Long.class);
            return new TwoFactorSettings(
                    generatedId,
                    settings.getUserId(),
                    settings.getOrganizationId(),
                    settings.isEnabled(),
                    settings.getDeliveryChannel(),
                    settings.getCreatedAt(),
                    settings.getUpdatedAt(),
                    0L);
        }
        long nextVersion = settings.getVersion() + 1;
        int updated = dsl.update(table("two_factor_settings"))
                .set(field("enabled"), settings.isEnabled())
                .set(field("delivery_channel"), settings.getDeliveryChannel().name())
                .set(field("updated_at"), settings.getUpdatedAt())
                .set(field("version"), nextVersion)
                .where(field("id", Long.class).eq(settings.getId()))
                .and(field("version", Long.class).eq(settings.getVersion()))
                .execute();
        if (updated == 0) {
            throw new OptimisticLockingFailureException(
                    "Two-factor settings were modified concurrently for user " + settings.getUserId());
        }
        return new TwoFactorSettings(
                settings.getId(),
                settings.getUserId(),
                settings.getOrganizationId(),
                settings.isEnabled(),
                settings.getDeliveryChannel(),
                settings.getCreatedAt(),
                settings.getUpdatedAt(),
                nextVersion);
    }
}
