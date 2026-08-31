package com.none.erp.servicejob.domain.repository;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface ServiceJobRepository {

    record ServiceJobRow(
            Long id,
            Long organizationId,
            String jobNo,
            Long customerId,
            String status,
            String description,
            OffsetDateTime openedAt,
            OffsetDateTime closedAt
    ) {
    }

    Long insert(
            Long organizationId,
            Long customerId,
            String jobNo,
            String description,
            OffsetDateTime openedAt,
            OffsetDateTime receivedAt
    );

    Optional<ServiceJobRow> updateStatus(
            Long id,
            Long organizationId,
            String status,
            OffsetDateTime closedAt,
            OffsetDateTime updatedAt
    );

    Optional<ServiceJobRow> findByIdAndOrganizationId(Long id, Long organizationId);
}
