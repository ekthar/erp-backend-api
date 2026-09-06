package com.none.erp.licensing.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.licensing.application.dto.LicenseDto;
import com.none.erp.licensing.domain.exception.LicensingExceptions;
import com.none.erp.licensing.domain.model.LicensePayload;
import com.none.erp.licensing.domain.repository.LicenseRepository;
import com.none.erp.licensing.infrastructure.crypto.LicenseKeySigner;
import com.none.erp.organization.contract.OrganizationContract;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Service-level behaviour of offline licensing: the free-tier fallback, the plan features
 * embedded in the issued payload, the signed key persisted as the single active license
 * row, and the offline validation constraints (signature, hardware fingerprint, grace).
 */
@ExtendWith(MockitoExtension.class)
class LicenseServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Mock private LicenseRepository repository;
    @Mock private com.none.erp.licensing.domain.repository.SubscriptionRepository subscriptionRepository;
    @Mock private OrganizationContract organizationContract;
    @Mock private LicenseKeySigner signer;

    private LicenseService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new LicenseService(repository, subscriptionRepository, organizationContract, signer, MAPPER, 0);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void issueFallsBackToTheFreePlanWhenNoSubscriptionExistsAndSignsThePayload() throws Exception {
        when(organizationContract.findCodeById(42L)).thenReturn(Optional.of("ACME"));
        when(repository.resolveCurrentPlan(42L)).thenReturn(Optional.of(new LicenseRepository.PlanSnapshot(
                1L, "FREE", "Free", 0, null, Map.of())));
        when(signer.sign(any())).thenReturn("signed.token.value");

        LicenseDto.LicenseIssuedResponse response = service.issue(
                new LicenseDto.IssueLicenseRequest(null, "HW-FINGERPRINT-1"));

        assertThat(response.planCode()).isEqualTo("FREE");
        assertThat(response.licenseKey()).isEqualTo("signed.token.value");
        assertThat(response.expiresAt()).isNull();
        assertThat(response.organizationCode()).isEqualTo("ACME");

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(signer).sign(payloadCaptor.capture());
        LicensePayload payload = MAPPER.readValue(payloadCaptor.getValue(), LicensePayload.class);
        assertThat(payload.organizationId()).isEqualTo(42L);
        assertThat(payload.organizationCode()).isEqualTo("ACME");
        assertThat(payload.hardwareFingerprint()).isEqualTo("HW-FINGERPRINT-1");
        assertThat(payload.licenseId()).isNotBlank();

        // The issued key is persisted as the single (upserted) active row per organization.
        ArgumentCaptor<LicenseRepository.LicenseKeyRow> rowCaptor =
                ArgumentCaptor.forClass(LicenseRepository.LicenseKeyRow.class);
        verify(repository).insert(rowCaptor.capture());
        assertThat(rowCaptor.getValue().isActive()).isTrue();
        assertThat(rowCaptor.getValue().licenseKey()).isEqualTo("signed.token.value");
    }

    @Test
    void issueEmbedsThePaidPlanFeaturesAndSubscriptionExpiry() throws Exception {
        OffsetDateTime expiresAt = OffsetDateTime.now().plusMonths(1);
        when(organizationContract.findCodeById(42L)).thenReturn(Optional.of("ACME"));
        when(repository.resolveCurrentPlan(42L)).thenReturn(Optional.of(new LicenseRepository.PlanSnapshot(
                5L, "PRO", "Professional", 7, expiresAt, Map.of("MAX_STORES", 10L, "MAX_USERS", 25L))));
        when(signer.sign(any())).thenReturn("signed");

        LicenseDto.LicenseIssuedResponse response = service.issue(
                new LicenseDto.IssueLicenseRequest(null, "HW-1"));

        assertThat(response.features()).containsEntry("MAX_STORES", 10L);
        assertThat(response.gracePeriodDays()).isEqualTo(7);
        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(signer).sign(payloadCaptor.capture());
        LicensePayload payload = MAPPER.readValue(payloadCaptor.getValue(), LicensePayload.class);
        assertThat(payload.features()).containsEntry("MAX_USERS", 25L);
        assertThat(payload.expiresAt()).isEqualTo(expiresAt);
    }

    @Test
    void issueFailsWhenTheOrganizationDoesNotExist() {
        when(organizationContract.findCodeById(42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.issue(new LicenseDto.IssueLicenseRequest(null, "HW-1")))
                .isInstanceOf(LicensingExceptions.NotFound.class);
    }

    @Test
    void validateRejectsAWrongHardwareFingerprint() throws Exception {
        when(signer.verify("token")).thenReturn(MAPPER.writeValueAsString(new LicensePayload(
                "L-1", 42L, "ACME", "HW-1", "FREE", OffsetDateTime.now(), null, 0, Map.of())));

        LicenseDto.LicenseValidationResponse response = service.validate(
                new LicenseDto.ValidateLicenseRequest("token", "HW-OTHER"));

        assertThat(response.valid()).isFalse();
        assertThat(response.reason()).contains("different hardware fingerprint");
    }

    @Test
    void validateAcceptsAnExpiredLicenseWithinTheGraceWindowAndRecordsVerification() throws Exception {
        OffsetDateTime expired = OffsetDateTime.now().minusDays(2);
        when(signer.verify("token")).thenReturn(MAPPER.writeValueAsString(new LicensePayload(
                "L-1", 42L, "ACME", "HW-1", "PRO", expired.minusDays(30), expired, 7, Map.of())));

        LicenseDto.LicenseValidationResponse response = service.validate(
                new LicenseDto.ValidateLicenseRequest("token", "HW-1"));

        assertThat(response.valid()).isTrue();
        assertThat(response.gracePeriodDays()).isEqualTo(7);
        verify(repository).recordVerification(eq(42L), any());
    }

    @Test
    void validateRejectsALicenseBeyondItsGracePeriod() throws Exception {
        OffsetDateTime longExpired = OffsetDateTime.now().minusDays(30);
        when(signer.verify("token")).thenReturn(MAPPER.writeValueAsString(new LicensePayload(
                "L-1", 42L, "ACME", "HW-1", "PRO", longExpired.minusDays(365), longExpired, 7, Map.of())));

        LicenseDto.LicenseValidationResponse response = service.validate(
                new LicenseDto.ValidateLicenseRequest("token", "HW-1"));

        assertThat(response.valid()).isFalse();
        assertThat(response.reason()).contains("expired");
    }

    @Test
    void validationOfAnotherTenantsLicenseDoesNotTouchItsVerificationState() throws Exception {
        OffsetDateTime future = OffsetDateTime.now().plusYears(1);
        when(signer.verify("token")).thenReturn(MAPPER.writeValueAsString(new LicensePayload(
                "L-OTHER", 99L, "OTHER", "HW-1", "FREE", OffsetDateTime.now(), future, 0, Map.of())));

        LicenseDto.LicenseValidationResponse response = service.validate(
                new LicenseDto.ValidateLicenseRequest("token", null));

        assertThat(response.valid()).isTrue();
        verify(repository, org.mockito.Mockito.never()).recordVerification(any(), any());
    }

    @Test
    void activationBindsTheLicenseToTheCallerOrganizationWithoutAdminTargeting() throws Exception {
        when(organizationContract.findCodeById(42L)).thenReturn(Optional.of("ACME"));
        when(repository.resolveCurrentPlan(42L)).thenReturn(Optional.of(new LicenseRepository.PlanSnapshot(
                1L, "FREE", "Free", 0, null, Map.of())));
        when(signer.sign(any())).thenReturn("signed.device.token");

        // An explicit target organization must be ignored by activation.
        LicenseDto.LicenseIssuedResponse response = service.activate(
                new LicenseDto.IssueLicenseRequest(99L, "HW-POS-9"));

        assertThat(response.organizationCode()).isEqualTo("ACME");
        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(signer).sign(payloadCaptor.capture());
        assertThat(MAPPER.readValue(payloadCaptor.getValue(), LicensePayload.class).organizationId())
                .isEqualTo(42L);
    }

    @Test
    void aFeatureThePlanDoesNotMentionIsNotGated() {
        when(repository.resolveCurrentPlan(42L)).thenReturn(Optional.of(new LicenseRepository.PlanSnapshot(
                1L, "FREE", "Free", 0, null, Map.of())));
        when(repository.findFeatureQuota(1L, "MAX_WAREHOUSES")).thenReturn(java.util.Optional.empty());

        service.assertWithinQuota(42L, "MAX_WAREHOUSES", 9999);
    }

    @Test
    void anUnlimitedQuotaAllowsAnyUsage() {
        when(repository.resolveCurrentPlan(42L)).thenReturn(Optional.of(new LicenseRepository.PlanSnapshot(
                1L, "PRO", "Professional", 0, null, Map.of())));
        when(repository.findFeatureQuota(1L, "MAX_USERS")).thenReturn(java.util.Optional.of(
                new LicenseRepository.QuotaRule(true, null)));

        service.assertWithinQuota(42L, "MAX_USERS", 100_000);
    }

    @Test
    void exceedingAPlanQuotaIsRejected() {
        when(repository.resolveCurrentPlan(42L)).thenReturn(Optional.of(new LicenseRepository.PlanSnapshot(
                1L, "PRO", "Professional", 0, null, Map.of())));
        when(repository.findFeatureQuota(1L, "MAX_STORES")).thenReturn(java.util.Optional.of(
                new LicenseRepository.QuotaRule(true, 3L)));

        assertThatThrownBy(() -> service.assertWithinQuota(42L, "MAX_STORES", 3))
                .isInstanceOf(LicensingExceptions.QuotaExceeded.class)
                .hasMessageContaining("at most 3");
    }

    @Test
    void aDisabledFeatureAllowsNothing() {
        when(repository.resolveCurrentPlan(42L)).thenReturn(Optional.of(new LicenseRepository.PlanSnapshot(
                1L, "FREE", "Free", 0, null, Map.of())));
        when(repository.findFeatureQuota(1L, "RESTAURANTS_MODULE")).thenReturn(java.util.Optional.of(
                new LicenseRepository.QuotaRule(false, null)));

        assertThatThrownBy(() -> service.assertWithinQuota(42L, "RESTAURANTS_MODULE", 0))
                .isInstanceOf(LicensingExceptions.QuotaExceeded.class)
                .hasMessageContaining("not enabled");
    }

    @Test
    void currentPlanResolvesThroughTheRepository() {
        when(repository.resolveCurrentPlan(42L)).thenReturn(Optional.of(new LicenseRepository.PlanSnapshot(
                1L, "FREE", "Free", 0, null, Map.of("MAX_USERS", 2L))));

        LicenseDto.PlanResponse plan = service.currentPlan(42L);

        assertThat(plan.planCode()).isEqualTo("FREE");
        assertThat(plan.features()).containsEntry("MAX_USERS", 2L);
    }
}
