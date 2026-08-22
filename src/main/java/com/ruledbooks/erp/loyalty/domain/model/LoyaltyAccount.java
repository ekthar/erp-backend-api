package com.ruledbooks.erp.loyalty.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record LoyaltyAccount(Long id, Long customerId, String accountNo, BigDecimal pointsBalance,
                             BigDecimal monetaryBalance, String status, Long version,
                             OffsetDateTime createdAt, OffsetDateTime updatedAt) {}
