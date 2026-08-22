package com.ruledbooks.erp.sale.application.service;

import com.ruledbooks.erp.sale.domain.exception.SaleExceptions;
import com.ruledbooks.erp.sale.domain.model.Sale;
import com.ruledbooks.erp.sale.domain.repository.SaleRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Service
public class SaleFailureStateService {
    private final SaleRepository saleRepository;
    private final AuditLogWriter auditLogWriter;

    public SaleFailureStateService(SaleRepository saleRepository, AuditLogWriter auditLogWriter) {
        this.saleRepository = saleRepository;
        this.auditLogWriter = auditLogWriter;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Sale markPaymentFailed(Sale sale, Long organizationId, Long userId, Long expectedVersion, String message) {
        Sale failed = saleRepository.updateStatus(sale.getId(), organizationId, "PAYMENT_FAILED",
                        expectedVersion, OffsetDateTime.now())
                .orElseThrow(() -> new SaleExceptions.VersionConflict(sale.getId()));
        auditLogWriter.write(organizationId, userId, "SALE", sale.getId(), "PAYMENT_FAILED",
                null, "{\"message\":\"" + message.replace("\"", "'") + "\"}");
        return failed;
    }
}
