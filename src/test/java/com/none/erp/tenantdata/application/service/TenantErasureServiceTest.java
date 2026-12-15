package com.none.erp.tenantdata.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.tenantdata.infrastructure.persistence.jooq.JooqTenantDataRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DPDP erasure service: super-admin-only enforcement (403 otherwise), one transactional
 * pass over PII carriers, an erasure marker row, and an audit trail entry.
 */
@ExtendWith(MockitoExtension.class)
class TenantErasureServiceTest {

    private static final Long ORG = 42L;
    private static final Long REQUESTER = 7L;

    @Mock private JooqTenantDataRepository repository;
    @Mock private AuditLogWriter auditLogWriter;

    private TenantErasureService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(REQUESTER, 1L, java.util.List.of("SUPERADMIN"));
        service = new TenantErasureService(repository, auditLogWriter, mapper());
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    private static ObjectMapper mapper() {
        return new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @Test
    void nonSuperAdminIsRejectedWith403BeforeAnyWrite() {
        CurrentUserContext.set(REQUESTER, ORG, java.util.List.of("ORGADMIN"));

        assertThatThrownBy(() -> service.erase(new TenantErasureService.ErasureRequest(ORG)))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("super administrators");

        verify(repository, never()).eraseTenantPii(anyLong());
        verify(repository, never()).insertErasureLog(anyLong(), anyLong(), any(), any());
        verifyNoAuditWrites();
    }

    @Test
    void erasureRedactsPiiWritesTheMarkerAndAudits() {
        when(repository.eraseTenantPii(ORG))
                .thenReturn(new JooqTenantDataRepository.ErasureCounts(5, 9, 3));

        TenantErasureService.ErasureReceipt receipt = service.erase(new TenantErasureService.ErasureRequest(ORG));

        assertThat(receipt.organizationId()).isEqualTo(ORG);
        assertThat(receipt.requestedBy()).isEqualTo(REQUESTER);
        assertThat(receipt.partiesRedacted()).isEqualTo(5);
        assertThat(receipt.addressesCleared()).isEqualTo(9);
        assertThat(receipt.usersDeactivated()).isEqualTo(3);

        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(repository).insertErasureLog(eq(ORG), eq(REQUESTER), any(), summary.capture());
        assertThat(summary.getValue())
                .contains("\"organizationId\":42")
                .contains("\"financialRowsRetained\":true");

        verify(auditLogWriter).write(eq(ORG), eq(REQUESTER), eq("ORGANIZATION"), eq(ORG),
                eq("ERASE"), eq(null), summary.capture());
        assertThat(summary.getValue()).contains("\"usersDeactivated\":3");
    }

    @Test
    void missingOrganizationTargetIsRejected() {
        assertThatThrownBy(() -> service.erase(new TenantErasureService.ErasureRequest(null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("organization ID must be provided");

        verify(repository, never()).eraseTenantPii(anyLong());
        verifyNoAuditWrites();
    }

    private void verifyNoAuditWrites() {
        verify(auditLogWriter, never()).write(any(), any(), any(), any(), any(), any(), any());
    }
}
