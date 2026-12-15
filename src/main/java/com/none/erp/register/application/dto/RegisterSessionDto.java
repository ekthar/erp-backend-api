package com.none.erp.register.application.dto;

import com.none.erp.register.application.dto.RegisterDto.RegisterResponse;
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

    /**
     * Back-office request to post a closed session's cash variance to the ledger.
     * A shortage (negative variance) debits {@code varianceAccountId} and credits
     * {@code cashAccountId}; an excess (positive variance) is reversed.
     */
    public record PostVarianceRequest(
            @NotNull Long cashAccountId,
            @NotNull Long varianceAccountId,
            boolean postToEmployee,
            Long employeeId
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

    /**
     * Single-session day (counter shift) breakdown. Mirrors the fields exposed by
     * the {@code counter_shift} report data source; the derivation of every amount
     * is documented on {@link com.none.erp.register.domain.model.RegisterSessionDayTotals}.
     */
    public record DayReportResponse(
            Long sessionId,
            Long registerId,
            LocalDate businessDate,
            String shiftName,
            String status,
            String dayCloseStatus,
            BigDecimal openingPhysicalCash,
            BigDecimal openingSystemCash,
            BigDecimal cashSaleAmount,
            BigDecimal cardSaleAmount,
            BigDecimal upiAmount,
            BigDecimal cardAmount,
            BigDecimal couponAmount,
            BigDecimal redeemAmount,
            BigDecimal creditAmount,
            BigDecimal salesReturnAmount,
            BigDecimal srAdjustedAmount,
            BigDecimal refundAmount,
            BigDecimal prepaidCouponAmount,
            BigDecimal adjustAmount,
            BigDecimal cashBalance,
            BigDecimal closingPhysicalCash,
            BigDecimal closingSystemCash,
            BigDecimal grandTotal,
            UserSummaryResponse employee
    ) {}
}