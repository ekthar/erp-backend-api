package com.none.erp.licensing.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.licensing.application.dto.LicenseDto;
import com.none.erp.licensing.contract.LicensingContract;
import com.none.erp.licensing.domain.exception.LicensingExceptions;
import com.none.erp.licensing.domain.model.LicensePayload;
import com.none.erp.licensing.domain.repository.LicenseRepository;
import com.none.erp.licensing.domain.repository.SubscriptionRepository;
import com.none.erp.licensing.infrastructure.crypto.LicenseKeySigner;
import com.none.erp.organization.contract.OrganizationContract;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Offline software licensing: issues signed license keys bound to an organization, a plan
 * and a hardware fingerprint, and validates them without any database access (signature,
 * expiry/grace window and fingerprint are all checked from the key itself). Organizations
 * without an active subscription resolve to the seeded FREE plan, so free and paid tiers
 * flow through the exact same path.
 */
@Service
public class LicenseService implements LicensingContract {

    private static final Logger log = LoggerFactory.getLogger(LicenseService.class);

    private final LicenseRepository repository;
    private final SubscriptionRepository subscriptionRepository;
    private final OrganizationContract organizationContract;
    private final LicenseKeySigner signer;
    private final ObjectMapper objectMapper;
    private final int subscriptionGraceDays;

    public LicenseService(LicenseRepository repository,
                          SubscriptionRepository subscriptionRepository,
                          OrganizationContract organizationContract,
                          LicenseKeySigner signer,
                          ObjectMapper objectMapper,
                          @Value("${licensing.expiry.grace-days:0}") int subscriptionGraceDays) {
        this.repository = repository;
        this.subscriptionRepository = subscriptionRepository;
        this.organizationContract = organizationContract;
        this.signer = signer;
        this.objectMapper = objectMapper;
        this.subscriptionGraceDays = subscriptionGraceDays;
    }

    @Transactional
    public LicenseDto.LicenseIssuedResponse issue(LicenseDto.IssueLicenseRequest request) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(request.organizationId());
        return issueForOrganization(organizationId, request.hardwareFingerprint());
    }

    /**
     * Device self-service activation: binds a license to the caller's own organization and
     * hardware fingerprint, so a POS terminal can obtain (or re-obtain) its license without
     * an administrator issuing one. Never targets another tenant.
     */
    @Transactional
    public LicenseDto.LicenseIssuedResponse activate(LicenseDto.IssueLicenseRequest request) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
        return issueForOrganization(organizationId, request.hardwareFingerprint());
    }

    @Override
    public void assertWithinQuota(Long organizationId, String featureKey, long currentUsage) {
        LicenseRepository.PlanSnapshot plan = resolvePlan(organizationId);
        LicenseRepository.QuotaRule rule = repository.findFeatureQuota(plan.planId(), featureKey).orElse(null);
        if (rule == null) {
            return; // the plan does not gate this feature
        }
        if (!rule.enabled()) {
            throw new LicensingExceptions.QuotaExceeded(
                    "Feature '" + featureKey + "' is not enabled on plan " + plan.planCode());
        }
        if (rule.quotaLimit() != null && currentUsage >= rule.quotaLimit()) {
            throw new LicensingExceptions.QuotaExceeded(
                    "Plan " + plan.planCode() + " allows at most " + rule.quotaLimit()
                            + " for '" + featureKey + "' and " + currentUsage + " are already in use");
        }
    }

    @Override
    public void assertSubscriptionAllowsTransactions(Long organizationId) {
        if (!subscriptionRepository.isOrganizationActive(organizationId)) {
            throw new LicensingExceptions.SubscriptionExpired(
                    "Organization " + organizationId + " is deactivated; new transactions are blocked");
        }
        Optional<SubscriptionRepository.SubscriptionSnapshot> subscription =
                subscriptionRepository.findCurrentByOrganizationId(organizationId);
        if (subscription.isEmpty()) {
            // FREE tier: an organization without a subscription row is allowed (documented).
            return;
        }
        SubscriptionRepository.SubscriptionSnapshot snapshot = subscription.get();
        OffsetDateTime now = OffsetDateTime.now();
        switch (snapshot.status() == null ? "" : snapshot.status()) {
            case "TRIALING" -> {
                if (snapshot.trialEndsAt() != null && now.isAfter(snapshot.trialEndsAt())) {
                    throw new LicensingExceptions.SubscriptionExpired(
                            "Trial ended on " + snapshot.trialEndsAt() + "; renew the subscription to continue");
                }
            }
            case "ACTIVE" -> {
                // the expiry job moves lapsed rows out of ACTIVE; treat ACTIVE as allowed
            }
            case "PAST_DUE" -> {
                OffsetDateTime graceDeadline = snapshot.endDate().plusDays(Math.max(0, subscriptionGraceDays));
                if (now.isAfter(graceDeadline)) {
                    throw new LicensingExceptions.SubscriptionExpired(
                            "Subscription ended on " + snapshot.endDate()
                                    + " and the " + subscriptionGraceDays + "-day grace window elapsed on "
                                    + graceDeadline + "; settle the outstanding invoice to continue");
                }
            }
            default -> throw new LicensingExceptions.SubscriptionExpired(
                    "Subscription status " + snapshot.status() + " does not allow new transactions");
        }
    }

    private LicenseDto.LicenseIssuedResponse issueForOrganization(Long organizationId, String hardwareFingerprint) {
        String organizationCode = organizationContract.findCodeById(organizationId)
                .orElseThrow(() -> new LicensingExceptions.NotFound("Organization not found: " + organizationId));

        LicenseRepository.PlanSnapshot plan = resolvePlan(organizationId);

        OffsetDateTime now = OffsetDateTime.now();
        LicensePayload payload = new LicensePayload(
                UUID.randomUUID().toString(),
                organizationId,
                organizationCode,
                hardwareFingerprint,
                plan.planCode(),
                now,
                plan.expiresAt(),
                plan.gracePeriodDays(),
                plan.features());

        String licenseKey = signer.sign(toJson(payload));
        // license_keys carries UNIQUE(organization_id): the upsert replaces the previous
        // license so re-issuance (e.g. a hardware change) keeps exactly one row per tenant.
        repository.insert(new LicenseRepository.LicenseKeyRow(
                null, organizationId, licenseKey, hardwareFingerprint,
                now, plan.expiresAt(), true, null));
        log.info("Issued license {} for organization {} on plan {}", payload.licenseId(), organizationCode,
                plan.planCode());

        return new LicenseDto.LicenseIssuedResponse(
                payload.licenseId(),
                licenseKey,
                organizationCode,
                plan.planCode(),
                now,
                plan.expiresAt(),
                plan.gracePeriodDays(),
                plan.features());
    }

    /**
     * Pure offline validation: verifies the signature and the expiry/grace/fingerprint
     * constraints from the key alone. Business-level failures (expired, wrong hardware)
     * return {@code valid=false} with a reason; a malformed or tampered key throws
     * {@link LicensingExceptions.InvalidLicense} (HTTP 400).
     */
    public LicenseDto.LicenseValidationResponse validate(LicenseDto.ValidateLicenseRequest request) {
        LicensePayload payload = parse(signer.verify(request.licenseKey()));

        if (request.hardwareFingerprint() != null && !request.hardwareFingerprint().isBlank()
                && !request.hardwareFingerprint().equals(payload.hardwareFingerprint())) {
            return invalid("License is bound to a different hardware fingerprint");
        }
        if (payload.expiresAt() != null) {
            OffsetDateTime graceDeadline = payload.expiresAt().plusDays(payload.gracePeriodDays());
            if (OffsetDateTime.now().isAfter(graceDeadline)) {
                return invalid("License expired on " + payload.expiresAt()
                        + (payload.gracePeriodDays() > 0 ? " (grace until " + graceDeadline + ")" : ""));
            }
        }

        recordVerificationIfTenantMatches(payload);
        return new LicenseDto.LicenseValidationResponse(
                true,
                null,
                payload.licenseId(),
                payload.organizationId(),
                payload.organizationCode(),
                payload.planCode(),
                payload.issuedAt(),
                payload.expiresAt(),
                payload.gracePeriodDays(),
                payload.features());
    }

    private LicenseRepository.PlanSnapshot resolvePlan(Long organizationId) {
        return repository.resolveCurrentPlan(organizationId)
                .orElseThrow(() -> new LicensingExceptions.Conflict(
                        "No plan is available for organization " + organizationId
                                + " and the FREE plan is not seeded"));
    }

    @Transactional(readOnly = true)
    public LicenseDto.PlanResponse currentPlan(Long organizationId) {
        LicenseRepository.PlanSnapshot plan = resolvePlan(organizationId);
        return new LicenseDto.PlanResponse(
                plan.planCode(), plan.planName(), plan.gracePeriodDays(), plan.expiresAt(), plan.features());
    }

    /**
     * The online path additionally records the verification on the license row — only when
     * the validated license belongs to the caller's own tenant (or a superadmin), so a
     * captured license key cannot be used to probe other tenants' verification state.
     */
    private void recordVerificationIfTenantMatches(LicensePayload payload) {
        Long callerOrganization = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        boolean superAdmin = CurrentUserContext.isSuperAdmin();
        if (payload.organizationId() != null
                && (superAdmin || payload.organizationId().equals(callerOrganization))) {
            repository.recordVerification(payload.organizationId(), OffsetDateTime.now());
        }
    }

    private static LicenseDto.LicenseValidationResponse invalid(String reason) {
        return new LicenseDto.LicenseValidationResponse(false, reason, null, null, null, null,
                null, null, 0, Map.of());
    }

    private LicensePayload parse(String payloadJson) {
        try {
            return objectMapper.readValue(payloadJson, LicensePayload.class);
        } catch (JsonProcessingException e) {
            throw new LicensingExceptions.InvalidLicense("License payload is not readable");
        }
    }

    private String toJson(LicensePayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize license payload", e);
        }
    }
}
