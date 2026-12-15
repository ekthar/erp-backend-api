package com.none.erp.weighing.application.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class WeighingDto {

    private WeighingDto() {
    }

    public record WeighingRecordResponse(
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

    public record ImportRowError(
            int rowNumber,
            String ticketNumber,
            String message
    ) {
    }

    public record ImportResponse(
            int totalRows,
            int imported,
            int skipped,
            List<ImportRowError> errors
    ) {
    }
}
