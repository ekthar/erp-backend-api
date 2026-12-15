package com.none.erp.servicejob.application.service;

import com.none.erp.servicejob.application.dto.ServiceJobDto.CreateServiceJobRequest;
import com.none.erp.servicejob.application.dto.ServiceJobDto.StatusRequest;
import com.none.erp.servicejob.domain.repository.ServiceJobRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit coverage for {@link ServiceJobService} against the {@link ServiceJobRepository} port:
 * organization-context requirement, status validation, and the null-row failure branches.
 */
@ExtendWith(MockitoExtension.class)
class ServiceJobServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @Mock
    private ServiceJobRepository serviceJobRepository;

    private ServiceJobService service;

    @BeforeEach
    void setUp() {
        service = new ServiceJobService(serviceJobRepository);
    }

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void createJobThrowsWhenNoOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID); // org is null for superadmin context

        assertThatThrownBy(() -> service.createJob(new CreateServiceJobRequest(1L, "  fix printer  ")))
                .isInstanceOf(MissingOrganizationContextException.class);
        verifyNoInteractions(serviceJobRepository);
    }

    @Test
    void createJobThrowsWhenInsertReturnsNullId() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(serviceJobRepository.insert(eq(ORG_ID), eq(1L), any(), any(), any(), any())).thenReturn(null);

        assertThatThrownBy(() -> service.createJob(new CreateServiceJobRequest(1L, "fix printer")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Service job was not created");
    }

    @Test
    void setJobStatusRejectsInvalidStatus() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);

        assertThatThrownBy(() -> service.setJobStatus(1L, new StatusRequest("bogus")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid service job status");
        verifyNoInteractions(serviceJobRepository);
    }

    @Test
    void setJobStatusThrowsWhenRowNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        // The current status lookup happens before any status update is attempted.
        when(serviceJobRepository.findByIdAndOrganizationId(1L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.setJobStatus(1L, new StatusRequest("closed")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Service job was not found");
    }

    @Test
    void setJobStatusRejectsIllegalTransition() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        ServiceJobRepository.ServiceJobRow closedRow = new ServiceJobRepository.ServiceJobRow(
                1L, ORG_ID, "JOB-1", 2L, "CLOSED", "fix printer",
                java.time.OffsetDateTime.now(), java.time.OffsetDateTime.now());
        when(serviceJobRepository.findByIdAndOrganizationId(1L, ORG_ID)).thenReturn(Optional.of(closedRow));

        assertThatThrownBy(() -> service.setJobStatus(1L, new StatusRequest("open")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Illegal service job status transition from CLOSED to OPEN");
        verify(serviceJobRepository, never()).updateStatus(any(), any(), any(), any(), any());
    }

    @Test
    void setJobStatusRequiresOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.setJobStatus(1L, new StatusRequest("closed")))
                .isInstanceOf(MissingOrganizationContextException.class);
    }
}
