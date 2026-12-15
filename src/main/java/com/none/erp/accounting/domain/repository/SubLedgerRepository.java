package com.none.erp.accounting.domain.repository;

import com.none.erp.accounting.domain.model.SubLedgerRow;

import java.time.LocalDate;
import java.util.List;

public interface SubLedgerRepository {

    List<SubLedgerRow> listReceivables(Long organizationId, int limit, int offset);
    long countReceivables(Long organizationId);
    List<SubLedgerRow> receivablesForParty(Long organizationId, Long customerId);
    List<SubLedgerRow> receivablesAsOf(Long organizationId, LocalDate asOfDate);

    List<SubLedgerRow> listPayables(Long organizationId, int limit, int offset);
    long countPayables(Long organizationId);
    List<SubLedgerRow> payablesForParty(Long organizationId, Long supplierId);
    List<SubLedgerRow> payablesAsOf(Long organizationId, LocalDate asOfDate);
}
