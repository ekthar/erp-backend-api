package com.ruledbooks.erp.register.application.dto;

import com.ruledbooks.erp.register.application.dto.RegisterDto.RegisterResponse;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public class RegisterSessionDto {

    public record OpenSessionRequest(
            @NotNull Long registerId,
            @NotNull BigDecimal openingCash,
            @NotNull LocalDate businessDate
    ) {}

    public record CloseSessionRequest(
            @NotNull BigDecimal closingCash,
            BigDecimal expectedCash
    ) {}

    public record UserSummaryResponse(
            Long id,
            String name,
            String email
    ) {}

    public record RegisterSessionResponse(
            Long id,
            Long registerId,
            RegisterResponse register,
            UserSummaryResponse openedBy,
            UserSummaryResponse closedBy,
            OffsetDateTime openedAt,
            OffsetDateTime closedAt,
            BigDecimal openingCash,
            BigDecimal expectedCash,
            BigDecimal closingCash,
            BigDecimal variance,
            String status,
            LocalDate businessDate,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {}
}