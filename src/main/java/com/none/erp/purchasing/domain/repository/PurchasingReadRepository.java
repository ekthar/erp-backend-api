package com.none.erp.purchasing.domain.repository;

import com.none.erp.purchasing.application.dto.PurchasingDto;
import java.util.List;
import java.util.Optional;

public interface PurchasingReadRepository {

    List<PurchasingDto.ReceiptRow> listReceipts(Long organizationId, int limit, int offset);

    long countReceipts(Long organizationId);

    List<PurchasingDto.InvoiceRow> listInvoices(Long organizationId, Long supplierId, int limit, int offset);

    long countInvoices(Long organizationId, Long supplierId);

    List<PurchasingDto.PayableDocument> findPayableDocuments(Long organizationId, Long supplierId);

    Optional<Long> storeIdForOrganization(Long organizationId, Long storeId);
}