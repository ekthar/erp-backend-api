package com.none.erp.customer.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record CustomerGroup(Long id, Long organizationId, String name, Long priceListId,
                            BigDecimal discountPercent, Long version,
                            OffsetDateTime createdAt, OffsetDateTime updatedAt,
                            Long createdBy, Long updatedBy) {}
