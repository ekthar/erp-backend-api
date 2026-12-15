package com.none.erp.servicejob.application.service;

import com.none.erp.servicejob.application.dto.ServiceJobDto;
import com.none.erp.servicejob.domain.model.ServiceJobStatus;
import com.none.erp.servicejob.domain.repository.ServiceJobRepository;
import com.none.erp.servicejob.domain.repository.ServiceJobRepository.ServiceJobRow;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.domain.status.StatusTransitions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

@Service
public class ServiceJobService {

    // The API gate accepts a subset of the full schema vocabulary in V509.
    private static final Set<ServiceJobStatus> API_STATUSES = EnumSet.of(
            ServiceJobStatus.OPEN, ServiceJobStatus.IN_PROGRESS, ServiceJobStatus.READY,
            ServiceJobStatus.CLOSED, ServiceJobStatus.CANCELLED);

    private final ServiceJobRepository serviceJobRepository;

    public ServiceJobService(ServiceJobRepository serviceJobRepository) {
        this.serviceJobRepository = serviceJobRepository;
    }

    @Transactional
    public ServiceJobDto.ServiceJobResponse createJob(ServiceJobDto.CreateServiceJobRequest request) {
        Long org = requiredOrg();
        String jobNo = "JOB-" + serviceJobRepository.nextJobNumber();
        String desc = request.description().trim();
        OffsetDateTime now = OffsetDateTime.now();
        Long id = serviceJobRepository.insert(org, request.customerId(), jobNo, desc, now, now);
        if (id == null) {
            throw new IllegalStateException("Service job was not created");
        }
        ServiceJobRow row = serviceJobRepository.findByIdAndOrganizationId(id, org)
                .orElseThrow(() -> new IllegalStateException("Service job was not created"));
        return job(row);
    }

    @Transactional
    public ServiceJobDto.ServiceJobResponse setJobStatus(Long id, ServiceJobDto.StatusRequest request) {
        Long org = requiredOrg();
        String normalized = request.status().trim().toUpperCase(Locale.ROOT);
        ServiceJobStatus jobStatus;
        try {
            jobStatus = ServiceJobStatus.fromCode(normalized);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid service job status");
        }
        if (!API_STATUSES.contains(jobStatus)) {
            throw new IllegalArgumentException("Invalid service job status");
        }
        String currentStatus = serviceJobRepository.findByIdAndOrganizationId(id, org)
                .orElseThrow(() -> new IllegalArgumentException("Service job was not found"))
                .status();
        StatusTransitions.require(ServiceJobStatus.fromCode(currentStatus), jobStatus,
                () -> new IllegalStateException("Illegal service job status transition from "
                        + currentStatus + " to " + normalized));
        OffsetDateTime now = OffsetDateTime.now();
        ServiceJobRow row = serviceJobRepository
                .updateStatus(id, org, jobStatus.code(),
                        jobStatus == ServiceJobStatus.CLOSED ? now : null, now)
                .orElseThrow(() -> new IllegalArgumentException("Service job was not found"));
        return job(row);
    }

    private Long requiredOrg() {
        Long id = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        if (id == null) {
            throw new MissingOrganizationContextException();
        }
        return id;
    }

    private ServiceJobDto.ServiceJobResponse job(ServiceJobRow row) {
        return new ServiceJobDto.ServiceJobResponse(
                row.id(), row.organizationId(), row.jobNo(), row.customerId(), row.status(),
                row.description(), row.openedAt(), row.closedAt());
    }
}
