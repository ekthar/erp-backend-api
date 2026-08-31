package com.none.erp.weighing.domain.repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface WeighingRepository {

    record WeighingRow(
            Long id,
            Long organizationId,
            String ticketNumber,
            String deviceIdentifier,
            String vehicleNumber,
            String material,
            BigDecimal grossWeight,
            BigDecimal tareWeight,
            BigDecimal netWeight,
            String unit,
            OffsetDateTime weighedAt,
            Long importedBy,
            OffsetDateTime createdAt
    ) {
    }

    record ImportRow(
            String ticketNumber,
            String vehicleNumber,
            String material,
            BigDecimal grossWeight,
            BigDecimal tareWeight,
            BigDecimal netWeight,
            String unit,
            OffsetDateTime weighedAt
    ) {
    }

    boolean insertImportRow(Long organizationId, Long createdBy, OffsetDateTime updatedAt, ImportRow row);

    List<WeighingRow> findByOrganizationId(Long organizationId, int limit, int offset);

    long countByOrganizationId(Long organizationId);

    Optional<WeighingRow> findByIdAndOrganizationId(Long id, Long organizationId);
}
