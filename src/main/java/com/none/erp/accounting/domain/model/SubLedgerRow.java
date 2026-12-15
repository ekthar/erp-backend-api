package com.none.erp.accounting.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A single AR/AP sub-ledger movement, normalized across accounts_receivable and
 * accounts_payable. {@code partyId} is the customer id (AR) or supplier id (AP).
 */
public record SubLedgerRow(
        Long id,
        Long organizationId,
        Long partyId,
        String documentType,
        Long documentId,
        BigDecimal debit,
        BigDecimal credit,
        BigDecimal balance,
        LocalDate dueDate
) { }
