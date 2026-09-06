package com.none.erp.licensing.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.licensing.domain.exception.LicensingExceptions;
import com.none.erp.licensing.domain.repository.LicenseRepository;
import com.none.erp.licensing.domain.repository.SubscriptionRepository;
import com.none.erp.licensing.infrastructure.crypto.LicenseKeySigner;
import com.none.erp.organization.contract.OrganizationContract;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * Allow/deny matrix of the {@code assertSubscriptionAllowsTransactions} guard:
 * FREE (no row) allowed, TRIALING allowed until trial_ends_at, ACTIVE allowed,
 * PAST_DUE allowed within grace and blocked beyond it, EXPIRED/CANCELLED blocked,
 * and a deactivated (erased) organization blocks everything.
 */
@ExtendWith(MockitoExtension.class)
class LicenseServiceSubscriptionGuardTest {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private static final Long ORG = 42L;

    @Mock private LicenseRepository repository;
    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private OrganizationContract organizationContract;
    @Mock private LicenseKeySigner signer;

    private LicenseService service;

    @BeforeEach
    void setUp() {
        service = new LicenseService(repository, subscriptionRepository, organizationContract,
                signer, MAPPER, 7);
    }

    private void subscription(String status, OffsetDateTime trialEndsAt, OffsetDateTime endDate) {
        lenient().when(subscriptionRepository.isOrganizationActive(ORG)).thenReturn(true);
        lenient().when(subscriptionRepository.findCurrentByOrganizationId(ORG))
                .thenReturn(Optional.of(new SubscriptionRepository.SubscriptionSnapshot(status, trialEndsAt, endDate)));
    }

    @Test
    void freeTierOrganizationWithoutSubscriptionRowIsAllowed() {
        lenient().when(subscriptionRepository.isOrganizationActive(ORG)).thenReturn(true);
        whenNoSubscription();

        assertThatCode(() -> service.assertSubscriptionAllowsTransactions(ORG)).doesNotThrowAnyException();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void trialingWithinTheTrialWindowIsAllowed() {
        subscription("TRIALING", OffsetDateTime.now().plusDays(3), OffsetDateTime.now().plusDays(30));

        assertThatCode(() -> service.assertSubscriptionAllowsTransactions(ORG)).doesNotThrowAnyException();
    }

    @Test
    void trialingBeyondTrialEndsAtIsBlocked() {
        subscription("TRIALING", OffsetDateTime.now().minusDays(1), OffsetDateTime.now().plusDays(30));

        assertThatThrownBy(() -> service.assertSubscriptionAllowsTransactions(ORG))
                .isInstanceOf(LicensingExceptions.SubscriptionExpired.class)
                .hasMessageContaining("Trial ended");
    }

    @Test
    void activeSubscriptionIsAllowed() {
        subscription("ACTIVE", null, OffsetDateTime.now().plusDays(2));

        assertThatCode(() -> service.assertSubscriptionAllowsTransactions(ORG)).doesNotThrowAnyException();
    }

    @Test
    void pastDueWithinTheGraceWindowIsAllowed() {
        subscription("PAST_DUE", null, OffsetDateTime.now().minusDays(3));

        assertThatCode(() -> service.assertSubscriptionAllowsTransactions(ORG)).doesNotThrowAnyException();
    }

    @Test
    void pastDueBeyondTheGraceWindowIsBlocked() {
        subscription("PAST_DUE", null, OffsetDateTime.now().minusDays(8));

        assertThatThrownBy(() -> service.assertSubscriptionAllowsTransactions(ORG))
                .isInstanceOf(LicensingExceptions.SubscriptionExpired.class)
                .hasMessageContaining("grace window elapsed");
    }

    @Test
    void expiredSubscriptionIsBlocked() {
        subscription("EXPIRED", null, OffsetDateTime.now().minusDays(40));

        assertThatThrownBy(() -> service.assertSubscriptionAllowsTransactions(ORG))
                .isInstanceOf(LicensingExceptions.SubscriptionExpired.class)
                .hasMessageContaining("EXPIRED");
    }

    @Test
    void cancelledSubscriptionIsBlocked() {
        subscription("CANCELLED", null, OffsetDateTime.now().plusDays(10));

        assertThatThrownBy(() -> service.assertSubscriptionAllowsTransactions(ORG))
                .isInstanceOf(LicensingExceptions.SubscriptionExpired.class)
                .hasMessageContaining("CANCELLED");
    }

    @Test
    void deactivatedErasedOrganizationIsBlockedEvenWithAHealthySubscription() {
        lenient().when(subscriptionRepository.isOrganizationActive(ORG)).thenReturn(false);

        assertThatThrownBy(() -> service.assertSubscriptionAllowsTransactions(ORG))
                .isInstanceOf(LicensingExceptions.SubscriptionExpired.class)
                .hasMessageContaining("deactivated");
    }

    private void whenNoSubscription() {
        lenient().when(subscriptionRepository.findCurrentByOrganizationId(ORG))
                .thenReturn(Optional.empty());
    }
}
