package com.none.erp.loyalty.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record LoyaltyTransaction(Long id, Long accountId, Long saleId, String transactionType,
                                 BigDecimal points, BigDecimal amount, String referenceNo,
                                 OffsetDateTime createdAt, String idempotencyKey) {}
