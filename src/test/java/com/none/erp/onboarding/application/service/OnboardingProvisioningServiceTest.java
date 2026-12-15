package com.none.erp.onboarding.application.service;

import com.none.erp.accounting.contract.ChartOfAccountsProvisioningContract;
import com.none.erp.auth.contract.RoleProvisioningContract;
import com.none.erp.store.contract.StoreProvisioningContract;
import com.none.erp.user.contract.UserProvisioningContract;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OnboardingProvisioningServiceTest {

    private static final Long ORG_ID = 42L;
    private static final Long STORE_ID = 5L;
    private static final Long USER_ID = 11L;

    @Mock
    ChartOfAccountsProvisioningContract chartOfAccountsProvisioningContract;

    @Mock
    RoleProvisioningContract roleProvisioningContract;

    @Mock
    StoreProvisioningContract storeProvisioningContract;

    @Mock
    UserProvisioningContract userProvisioningContract;

    @InjectMocks
    OnboardingProvisioningService service;

    private void stubHappyPath() {
        when(chartOfAccountsProvisioningContract.provisionBaseline(eq(ORG_ID), eq("INR")))
                .thenReturn(Map.of("CASH", 101L, "BANK", 102L, "AR", 103L));
        when(roleProvisioningContract.provisionSystemRoles(ORG_ID))
                .thenReturn(List.of("Organization Admin", "Store Manager"));
        when(storeProvisioningContract.provisionFirstStore(ORG_ID, "MAIN", "Acme - Main Branch"))
                .thenReturn(STORE_ID);
        when(userProvisioningContract.provisionAdminUser(eq(ORG_ID), eq("acme-admin"), eq(null),
                eq("Organization Admin"), anyString(), eq(STORE_ID)))
                .thenReturn(USER_ID);
    }

    @Test
    void happyPathProvisionsInOrderWithDefaults() {
        stubHappyPath();

        OnboardingProvisioningService.OnboardingResult result = service.provision(
                ORG_ID, "ACME", "Acme", "INR", null, null, null, null, null);

        InOrder inOrder = inOrder(chartOfAccountsProvisioningContract, roleProvisioningContract,
                storeProvisioningContract, userProvisioningContract);
        inOrder.verify(chartOfAccountsProvisioningContract).provisionBaseline(ORG_ID, "INR");
        inOrder.verify(roleProvisioningContract).provisionSystemRoles(ORG_ID);
        inOrder.verify(storeProvisioningContract).provisionFirstStore(ORG_ID, "MAIN", "Acme - Main Branch");
        inOrder.verify(userProvisioningContract).provisionAdminUser(eq(ORG_ID), eq("acme-admin"),
                isNull(), eq("Organization Admin"), anyString(), eq(STORE_ID));
        inOrder.verify(roleProvisioningContract).assignRoleToUser(ORG_ID, USER_ID, "Organization Admin");

        assertThat(result.accountsSeeded()).isEqualTo(3);
        assertThat(result.rolesCreated()).containsExactly("Organization Admin", "Store Manager");
        assertThat(result.storeId()).isEqualTo(STORE_ID);
        assertThat(result.storeCode()).isEqualTo("MAIN");
        assertThat(result.adminUserId()).isEqualTo(USER_ID);
        // Password was generated: it must be returned exactly once for one-time display.
        assertThat(result.generatedPassword()).isNotBlank().hasSize(16);
    }

    @Test
    void callerSuppliedCredentialsAreUsedAndNoPasswordIsGenerated() {
        when(chartOfAccountsProvisioningContract.provisionBaseline(eq(ORG_ID), eq("INR")))
                .thenReturn(Map.of("CASH", 101L));
        when(roleProvisioningContract.provisionSystemRoles(ORG_ID)).thenReturn(List.of());
        when(storeProvisioningContract.provisionFirstStore(ORG_ID, "hq", "Acme - Main Branch"))
                .thenReturn(STORE_ID);
        when(userProvisioningContract.provisionAdminUser(eq(ORG_ID), eq("bob"), eq("bob@acme.test"),
                eq("Organization Admin"), eq("supplied-secret"), eq(STORE_ID)))
                .thenReturn(USER_ID);

        OnboardingProvisioningService.OnboardingResult result = service.provision(
                ORG_ID, "ACME", "Acme", "INR", "bob", "bob@acme.test", "supplied-secret", "hq", null);

        verify(userProvisioningContract).provisionAdminUser(ORG_ID, "bob", "bob@acme.test",
                "Organization Admin", "supplied-secret", STORE_ID);
        // Store code is passed through and upper-cased in the response; name defaults when not supplied.
        verify(storeProvisioningContract).provisionFirstStore(ORG_ID, "hq", "Acme - Main Branch");
        // Caller supplied the password: no generated password is ever returned.
        assertThat(result.generatedPassword()).isNull();
        assertThat(result.storeCode()).isEqualTo("HQ");
        assertThat(result.rolesCreated()).isEmpty();
    }

    @Test
    void idempotentSkipPathReturnsResolvedArtifactsAndStillLinksAdmin() {
        // Everything already provisioned (e.g. retry after partial failure): accounts resolve
        // to existing ids, no new roles, store exists.
        when(chartOfAccountsProvisioningContract.provisionBaseline(eq(ORG_ID), eq("INR")))
                .thenReturn(Map.of("CASH", 101L, "BANK", 102L, "AR", 103L, "AP", 201L,
                        "GST_PAYABLE", 210L, "SALES", 401L, "PURCHASE", 501L, "CAPITAL", 301L,
                        "CASH_EXCESS_SHORTAGE", 514L));
        when(roleProvisioningContract.provisionSystemRoles(ORG_ID)).thenReturn(List.of());
        when(storeProvisioningContract.provisionFirstStore(ORG_ID, "MAIN", "Acme - Main Branch"))
                .thenReturn(STORE_ID);
        when(userProvisioningContract.provisionAdminUser(eq(ORG_ID), anyString(), eq(null),
                eq("Organization Admin"), anyString(), eq(STORE_ID)))
                .thenReturn(USER_ID);

        OnboardingProvisioningService.OnboardingResult result = service.provision(
                ORG_ID, "ACME", "Acme", "INR", null, null, null, null, null);

        assertThat(result.accountsSeeded()).isEqualTo(9);
        assertThat(result.rolesCreated()).isEmpty();
        assertThat(result.storeId()).isEqualTo(STORE_ID);
        // Admin user is still linked to the Organization Admin role on every run.
        verify(roleProvisioningContract).assignRoleToUser(ORG_ID, USER_ID, "Organization Admin");
        assertThat(result.generatedPassword()).isNotBlank();
    }

    @Test
    void provisioningFailurePropagatesAndOrganizationSetupStops() {
        when(chartOfAccountsProvisioningContract.provisionBaseline(eq(ORG_ID), eq("INR")))
                .thenReturn(Map.of());
        when(roleProvisioningContract.provisionSystemRoles(ORG_ID)).thenReturn(List.of());
        when(storeProvisioningContract.provisionFirstStore(anyLong(), anyString(), anyString()))
                .thenThrow(new IllegalArgumentException("Store code already exists"));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.provision(
                        ORG_ID, "ACME", "Acme", "INR", null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);

        // Later steps must not run: the surrounding org transaction rolls everything back.
        verify(userProvisioningContract, never()).provisionAdminUser(
                any(), anyString(), any(), anyString(), anyString(), any());
        verify(roleProvisioningContract, never()).assignRoleToUser(any(), any(), anyString());
    }
}
