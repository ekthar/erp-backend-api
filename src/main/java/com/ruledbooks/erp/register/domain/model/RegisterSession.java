package com.ruledbooks.erp.register.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public class RegisterSession {

    private final Long id;
    private final Long registerId;
    private final Register register; // Embedded FK object
    private final Long openedBy;
    private final UserSummary openedByUser; // Embedded FK object
    private final Long closedBy;
    private final UserSummary closedByUser; // Embedded FK object
    private final OffsetDateTime openedAt;
    private final OffsetDateTime closedAt;
    private final BigDecimal openingCash;
    private final BigDecimal expectedCash;
    private final BigDecimal closingCash;
    private final BigDecimal variance;
    private final String status;
    private final LocalDate businessDate;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;

    public RegisterSession(Long id, Long registerId, Register register, Long openedBy, UserSummary openedByUser,
                           Long closedBy, UserSummary closedByUser, OffsetDateTime openedAt, OffsetDateTime closedAt,
                           BigDecimal openingCash, BigDecimal expectedCash, BigDecimal closingCash, BigDecimal variance,
                           String status, LocalDate businessDate, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id = id;
        this.registerId = registerId;
        this.register = register;
        this.openedBy = openedBy;
        this.openedByUser = openedByUser;
        this.closedBy = closedBy;
        this.closedByUser = closedByUser;
        this.openedAt = openedAt;
        this.closedAt = closedAt;
        this.openingCash = openingCash;
        this.expectedCash = expectedCash;
        this.closingCash = closingCash;
        this.variance = variance;
        this.status = status;
        this.businessDate = businessDate;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public Long getRegisterId() { return registerId; }
    public Register getRegister() { return register; }
    public Long getOpenedBy() { return openedBy; }
    public UserSummary getOpenedByUser() { return openedByUser; }
    public Long getClosedBy() { return closedBy; }
    public UserSummary getClosedByUser() { return closedByUser; }
    public OffsetDateTime getOpenedAt() { return openedAt; }
    public OffsetDateTime getClosedAt() { return closedAt; }
    public BigDecimal getOpeningCash() { return openingCash; }
    public BigDecimal getExpectedCash() { return expectedCash; }
    public BigDecimal getClosingCash() { return closingCash; }
    public BigDecimal getVariance() { return variance; }
    public String getStatus() { return status; }
    public LocalDate getBusinessDate() { return businessDate; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }

    public record UserSummary(Long id, String name, String email) {}
}