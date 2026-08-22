package com.ruledbooks.erp.customer.domain.model;

import java.time.OffsetDateTime;

public record CustomerAddress(Long id, Long customerId, String addressType, String line1, String line2,
                              String city, String state, String stateCode, String postalCode,
                              String countryCode, boolean isDefault, Long version,
                              OffsetDateTime createdAt, OffsetDateTime updatedAt) {}
