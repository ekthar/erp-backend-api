package com.none.erp.servicejob.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class ServiceJobDto {

    private ServiceJobDto() { }

    public record CreateServiceJobRequest(Long customerId, @NotBlank @Size(max = 500) String description) { }

    public record ServiceJobResponse(Long id, Long organizationId, String jobNo, Long customerId,
                                     String status, String description, OffsetDateTime openedAt,
                                     OffsetDateTime closedAt) { }

    public record StatusRequest(@NotBlank String status) { }
}
