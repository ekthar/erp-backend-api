package com.none.erp.licensing.infrastructure.persistence.jooq;

import com.none.erp.licensing.domain.repository.LicenseRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ implementation over the V99 licensing tables. Licensing owns plans, plan_features,
 * subscriptions, subscription_history and license_keys (module-table-ownership.properties).
 */
@Repository
public class JooqLicenseRepository implements LicenseRepository {

    private static final Table<Record> PLANS = table("plans");
    private static final Table<Record> PLAN_FEATURES = table("plan_features");
    private static final Table<Record> SUBSCRIPTIONS = table("subscriptions");
    private static final Table<Record> LICENSE_KEYS = table("license_keys");

    private final DSLContext dsl;

    public JooqLicenseRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<PlanSnapshot> resolveCurrentPlan(Long organizationId) {
        Record subscriptionPlan = dsl.select(
                        field("p.id", Long.class).as("plan_id"),
                        field("p.code", String.class).as("plan_code"),
                        field("p.name", String.class).as("plan_name"),
                        field("p.grace_period_days", Integer.class).as("grace_period_days"),
                        field("s.end_date", OffsetDateTime.class).as("end_date"))
                .from(SUBSCRIPTIONS.as("s"))
                .join(PLANS.as("p")).on(field("p.id", Long.class).eq(field("s.plan_id", Long.class)))
                .where(field("s.organization_id", Long.class).eq(organizationId))
                .and(field("s.status", String.class).in("ACTIVE", "TRIALING"))
                .and(field("s.end_date", OffsetDateTime.class).gt(OffsetDateTime.now()))
                .orderBy(field("s.start_date", OffsetDateTime.class).desc())
                .limit(1)
                .fetchOne();
        if (subscriptionPlan != null) {
            return Optional.of(toSnapshot(subscriptionPlan));
        }
        // Free tier: an organization without any active subscription resolves to the
        // seeded FREE plan (perpetual — no expiry).
        Record freePlan = dsl.select(
                        field("id", Long.class).as("plan_id"),
                        field("code", String.class).as("plan_code"),
                        field("name", String.class).as("plan_name"),
                        field("grace_period_days", Integer.class).as("grace_period_days"))
                .from(PLANS)
                .where(field("code", String.class).eq("FREE"))
                .and(field("is_active", Boolean.class).eq(true))
                .fetchOne();
        return Optional.ofNullable(freePlan).map(plan -> toSnapshot(plan, null));
    }

    @Override
    public Optional<LicenseKeyRow> findActiveByOrganizationId(Long organizationId) {
        return dsl.select()
                .from(LICENSE_KEYS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("is_active", Boolean.class).eq(true))
                .fetchOptional(this::mapKey);
    }

    @Override
    public void insert(LicenseKeyRow row) {
        // license_keys carries UNIQUE(organization_id): re-issuance (e.g. a hardware
        // change) upserts the single row per organization instead of inserting a second
        // one. V99 declares no audit columns beyond created_at/updated_at.
        OffsetDateTime now = OffsetDateTime.now();
        dsl.insertInto(LICENSE_KEYS)
                .set(field("organization_id", Long.class), row.organizationId())
                .set(field("license_key", String.class), row.licenseKey())
                .set(field("hardware_fingerprint", String.class), row.hardwareFingerprint())
                .set(field("issued_at", OffsetDateTime.class), row.issuedAt())
                .set(field("expires_at", OffsetDateTime.class), row.expiresAt())
                .set(field("is_active", Boolean.class), row.isActive())
                .set(field("created_at", OffsetDateTime.class), now)
                .set(field("updated_at", OffsetDateTime.class), now)
                .onConflict(field("organization_id"))
                .doUpdate()
                .set(field("license_key", String.class), row.licenseKey())
                .set(field("hardware_fingerprint", String.class), row.hardwareFingerprint())
                .set(field("issued_at", OffsetDateTime.class), row.issuedAt())
                .set(field("expires_at", OffsetDateTime.class), row.expiresAt())
                .set(field("is_active", Boolean.class), row.isActive())
                .set(field("updated_at", OffsetDateTime.class), now)
                .execute();
    }

    @Override
    public int recordVerification(Long organizationId, OffsetDateTime verifiedAt) {
        return dsl.update(LICENSE_KEYS)
                .set(field("last_verified_at", OffsetDateTime.class), verifiedAt)
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("is_active", Boolean.class).eq(true))
                .execute();
    }

    @Override
    public Optional<QuotaRule> findFeatureQuota(Long planId, String featureKey) {
        return dsl.select(field("is_enabled", Boolean.class), field("quota_limit", Long.class))
                .from(PLAN_FEATURES)
                .where(field("plan_id", Long.class).eq(planId))
                .and(field("feature_key", String.class).eq(featureKey))
                .fetchOptional(r -> new QuotaRule(
                        Boolean.TRUE.equals(r.get("is_enabled", Boolean.class)),
                        r.get("quota_limit", Long.class)));
    }

    private PlanSnapshot toSnapshot(Record record) {
        return toSnapshot(record, record.get("end_date", OffsetDateTime.class));
    }

    private PlanSnapshot toSnapshot(Record record, OffsetDateTime expiresAt) {
        Long planId = record.get("plan_id", Long.class);
        Map<String, Long> features = new LinkedHashMap<>();
        var featureRows = dsl.select(field("feature_key", String.class), field("quota_limit", Long.class))
                .from(PLAN_FEATURES)
                .where(field("plan_id", Long.class).eq(planId))
                .and(field("is_enabled", Boolean.class).eq(true))
                .fetch();
        for (Record featureRow : featureRows) {
            features.put(featureRow.get("feature_key", String.class), featureRow.get("quota_limit", Long.class));
        }
        return new PlanSnapshot(
                planId,
                record.get("plan_code", String.class),
                record.get("plan_name", String.class),
                record.get("grace_period_days", Integer.class) == null ? 0 : record.get("grace_period_days", Integer.class),
                expiresAt,
                features);
    }

    private LicenseKeyRow mapKey(Record record) {
        return new LicenseKeyRow(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("license_key", String.class),
                record.get("hardware_fingerprint", String.class),
                record.get("issued_at", OffsetDateTime.class),
                record.get("expires_at", OffsetDateTime.class),
                Boolean.TRUE.equals(record.get("is_active", Boolean.class)),
                record.get("last_verified_at", OffsetDateTime.class));
    }
}
