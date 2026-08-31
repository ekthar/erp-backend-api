package com.none.erp.sale.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleStatus;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class SaleFailureStateService {
    private final SaleRepository saleRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public SaleFailureStateService(SaleRepository saleRepository, AuditLogWriter auditLogWriter,
                                   ObjectMapper objectMapper) {
        this.saleRepository = saleRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Sale markPaymentFailed(Sale sale, Long organizationId, Long userId, Long expectedVersion, String message) {
        Sale failed = saleRepository.updateStatus(sale.getId(), organizationId, SaleStatus.PAYMENT_FAILED.code(),
                        expectedVersion, OffsetDateTime.now())
                .orElseThrow(() -> new SaleExceptions.VersionConflict(sale.getId()));
        auditLogWriter.write(organizationId, userId, "SALE", sale.getId(), ActionType.PAYMENT_FAILED.name(),
                null, toJson(Map.of("message", message == null ? "Payment failed" : message)));
        return failed;
    }

    private String toJson(Map<String, Object> snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize payment failure details", exception);
        }
    }
}
