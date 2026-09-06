package com.none.erp.pdc.domain.repository;

import com.none.erp.pdc.domain.model.PdcDayLimit;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PdcDayLimitRepository {

    Optional<PdcDayLimit> find(Long organizationId, LocalDate limitDate);

    /** Upserts the (organization, date) limit row and returns the persisted entity. */
    PdcDayLimit upsert(Long organizationId, LocalDate limitDate, BigDecimal maxTotal, Long userId);

    /** Limits whose date falls within the inclusive range (either bound optional). */
    List<PdcDayLimit> findBetween(Long organizationId, LocalDate from, LocalDate to);
}
