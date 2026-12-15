package com.none.erp.licensing.domain.model;

import java.time.OffsetDateTime;
import java.util.Map;

/**
 * The offline license payload, signed into the license key. Field set matches the PR
 * feedback structure exactly; a missing {@code expiresAt} means a perpetual (lifetime)
 * license.
 */
public record LicensePayload(
        String licenseId,
        Long organizationId,
        String organizationCode,
        String hardwareFingerprint,
        String planCode,
        OffsetDateTime issuedAt,
        OffsetDateTime expiresAt,
        int gracePeriodDays,
        Map<String, Long> features) {
}
