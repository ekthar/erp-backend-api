package com.none.erp.tax.domain.repository;

import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.domain.model.TaxDocument;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TaxDocumentRepository {

    boolean existsBySaleId(Long organizationId, Long saleId);

    TaxDocument create(Long organizationId, Long storeId, Long customerId, Long saleId,
                       Long registrationId, String customerGstin,
                       String documentType, String invoiceNumber, String placeOfSupplyState,
                       BigDecimal totalTaxableAmount, BigDecimal totalTaxAmount);

    void createLines(Long taxDocumentId, List<TaxDto.LineResult> lines);

    Optional<TaxDocument> findById(Long organizationId, Long id);

    boolean updateStatus(Long organizationId, Long id, String newStatus, Long expectedVersion);

    boolean updateTotals(Long organizationId, Long id, BigDecimal taxableAmount, BigDecimal taxAmount, Long expectedVersion);

    void replaceLines(Long taxDocumentId, List<TaxDto.LineResult> lines);

    void writeEvent(Long documentId, String eventType, String irn, String errorMessage, String detail);

    String nextInvoiceNumber(Long organizationId, Long storeId, Long registrationId, LocalDate businessDate);
}
