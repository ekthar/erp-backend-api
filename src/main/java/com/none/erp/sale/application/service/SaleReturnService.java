package com.none.erp.sale.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.inventory.application.dto.InventoryDto;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleLine;
import com.none.erp.sale.domain.model.SaleReturn;
import com.none.erp.sale.domain.model.SaleReturnLine;
import com.none.erp.sale.domain.model.SaleReturnStatus;
import com.none.erp.sale.domain.model.SaleStatus;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.sale.event.SaleReturnedEvent;
import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.sale.domain.repository.SaleReturnRepository;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class SaleReturnService {

    private final SaleRepository saleRepository;
    private final SaleReturnRepository returnRepository;
    private final RegisterSessionRepository sessionRepository;
    private final ObjectProvider<SalePaymentPort> paymentPortProvider;
    private final InventoryMovementService inventoryMovementService;
    private final OutboxEventAppender outboxEventAppender;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public SaleReturnService(SaleRepository saleRepository,
                             SaleReturnRepository returnRepository,
                             RegisterSessionRepository sessionRepository,
                             ObjectProvider<SalePaymentPort> paymentPortProvider,
                             InventoryMovementService inventoryMovementService,
                             OutboxEventAppender outboxEventAppender,
                             AuditLogWriter auditLogWriter,
                             ObjectMapper objectMapper) {
        this.saleRepository = saleRepository;
        this.returnRepository = returnRepository;
        this.sessionRepository = sessionRepository;
        this.paymentPortProvider = paymentPortProvider;
        this.inventoryMovementService = inventoryMovementService;
        this.outboxEventAppender = outboxEventAppender;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public SaleDto.ReturnResponse create(Long saleId, SaleDto.CreateReturnRequest request) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        String idempotencyKey = request.idempotencyKey().trim();
        returnRepository.lockIdempotencyKey(organizationId, idempotencyKey);
        SaleReturn existing = returnRepository.findByIdempotencyKey(idempotencyKey, organizationId).orElse(null);
        if (existing != null) {
            if (!saleId.equals(existing.getSaleId())) {
                throw new SaleExceptions.Conflict("Return idempotency key is already used for another sale");
            }
            return mapToResponse(existing);
        }

        saleRepository.lockForUpdate(saleId, organizationId);
        Sale sale = saleRepository.findById(saleId, organizationId)
                .orElseThrow(() -> new SaleExceptions.NotFound(saleId));
        if (SaleStatus.fromCode(sale.getStatus()) != SaleStatus.COMPLETED) {
            throw new SaleExceptions.InvalidState(saleId, sale.getStatus());
        }

        Map<Long, SaleLine> linesById = new LinkedHashMap<>();
        sale.getLines().forEach(line -> linesById.put(line.getId(), line));
        Map<Long, BigDecimal> requestedByLine = new LinkedHashMap<>();
        for (SaleDto.ReturnLineRequest requestLine : request.lines()) {
            if (linesById.get(requestLine.originalSaleLineId()) == null) {
                throw new SaleExceptions.Conflict("Original sale line not found: " + requestLine.originalSaleLineId());
            }
            if (requestedByLine.put(requestLine.originalSaleLineId(), requestLine.quantity()) != null) {
                throw new SaleExceptions.Conflict("Duplicate original sale line: " + requestLine.originalSaleLineId());
            }
        }

        OffsetDateTime now = OffsetDateTime.now();
        List<SaleReturnLine> returnLines = requestedByLine.entrySet().stream().map(entry -> {
            Long originalLineId = entry.getKey();
            BigDecimal quantity = entry.getValue().setScale(6, RoundingMode.HALF_UP);
            SaleLine original = linesById.get(originalLineId);
            BigDecimal alreadyReturned = returnRepository.returnedQuantity(originalLineId, organizationId);
            BigDecimal maximum = original.getQuantity().add(original.getFreeQuantity());
            if (alreadyReturned.add(quantity).compareTo(maximum) > 0) {
                throw new SaleExceptions.Conflict("Returned quantity exceeds original quantity for sale line " + originalLineId);
            }

            BigDecimal alreadyRefunded = returnRepository.returnedRefundAmount(originalLineId, organizationId);
            BigDecimal remainingQuantity = maximum.subtract(alreadyReturned).setScale(6, RoundingMode.HALF_UP);
            BigDecimal remainingLineRefund = original.getNetAmount().subtract(alreadyRefunded).max(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal refund = remainingQuantity.signum() == 0
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : remainingLineRefund.multiply(quantity).divide(remainingQuantity, 2, RoundingMode.HALF_UP)
                    .min(remainingLineRefund).setScale(2, RoundingMode.HALF_UP);
            return new SaleReturnLine(null, null, originalLineId, original.getProductId(), original.getProductBatchId(),
                    original.getProductUnitId(), quantity, refund, now);
        }).toList();

        BigDecimal refundAmount = returnLines.stream().map(SaleReturnLine::refundAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        String returnToken = stableToken(organizationId + ":" + idempotencyKey);
        String returnNo = "RT-" + returnToken;
        String refundNo = "REF-" + returnToken;

        if (refundAmount.signum() > 0) {
            SalePaymentPort paymentPort = paymentPortProvider.getIfAvailable();
            if (paymentPort == null) {
                throw new IllegalStateException("Payment integration is not configured for refunds");
            }
            if (paymentPort.paymentMethodType(organizationId, request.refundPaymentMethodId()) == null) {
                throw new SaleExceptions.Conflict("Refund payment method is not active for the organization");
            }
            SalePaymentPort.PaymentRefundResult refundResult = paymentPort.refund(
                    organizationId, saleId, sale.getCurrency(), refundAmount,
                    request.refundPaymentMethodId(), request.reason().trim(), refundNo);
            if (refundResult == null || !refundResult.successful()) {
                throw new SaleExceptions.PaymentFailed(refundResult == null
                        ? "Refund failed" : refundResult.message());
            }
        }

        SaleReturn saleReturn = new SaleReturn(null, organizationId, saleId,
                returnNo, request.reason().trim(), SaleReturnStatus.COMPLETED.code(), now, now, idempotencyKey, refundAmount, returnLines);
        SaleReturn saved = returnRepository.create(saleReturn);

        RegisterWarehouseContext warehouse = warehouseFor(sale);
        for (SaleReturnLine line : saved.getLines()) {
            SaleLine original = linesById.get(line.originalSaleLineId());
            BigDecimal unitCost = original.getQuantity().signum() == 0
                    ? BigDecimal.ZERO
                    : original.getCostAmount().divide(original.getQuantity(), 6, RoundingMode.HALF_UP);
            inventoryMovementService.post(new InventoryDto.CreateMovementRequest(
                    warehouse.warehouseId(), line.productId(), line.productBatchId(), line.productUnitId(),
                    "RETURN", line.quantity(), unitCost, "SALE_RETURN", saved.getId(), saved.getReturnedAt(),
                    "sale-return:" + saved.getId() + ":line:" + line.originalSaleLineId()));
        }

        List<SaleReturnedEvent.Line> eventLines = saved.getLines().stream()
                .map(line -> new SaleReturnedEvent.Line(line.id(), line.originalSaleLineId(), line.productId(),
                        line.productBatchId(), line.productUnitId(), line.quantity(), line.refundAmount()))
                .toList();
        outboxEventAppender.append(new SaleReturnedEvent(
                organizationId, saved.getId(), saved.getSaleId(), saved.getReturnNo(), saved.getReason(),
                saved.getStatus(), saved.getRefundAmount(), sale.getCurrency(), eventLines,
                saved.getReturnedAt(), saved.getReturnedAt()));
        auditLogWriter.write(organizationId, userId, "SALE_RETURN", saved.getId(), ActionType.CREATE.name(), null,
                toAuditJson(saved));
        return mapToResponse(saved);
    }

    private String stableToken(String value) {
        return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8))
                .toString().replace("-", "").toUpperCase(Locale.ROOT).substring(0, 20);
    }

    private RegisterWarehouseContext warehouseFor(Sale sale) {
        RegisterSession session = sessionRepository.findByIdAndStoreId(sale.getRegisterSessionId(), sale.getStoreId())
                .orElseThrow(() -> new SaleExceptions.SessionNotFound(sale.getRegisterSessionId()));
        Long warehouseId = session.getRegister().getWarehouseId();
        if (warehouseId == null) {
            throw new SaleExceptions.Conflict("Register has no inventory warehouse configured");
        }
        return new RegisterWarehouseContext(warehouseId);
    }

    private SaleDto.ReturnResponse mapToResponse(SaleReturn saleReturn) {
        List<SaleDto.ReturnLineResponse> lines = saleReturn.getLines().stream().map(line ->
                new SaleDto.ReturnLineResponse(line.id(), line.originalSaleLineId(), line.productId(), line.productBatchId(),
                        line.productUnitId(), line.quantity(), line.refundAmount(), line.createdAt())).toList();
        return new SaleDto.ReturnResponse(saleReturn.getId(), saleReturn.getOrganizationId(), saleReturn.getSaleId(),
                saleReturn.getReturnNo(), saleReturn.getReason(), saleReturn.getStatus(), saleReturn.getRefundAmount(),
                saleReturn.getReturnedAt(), saleReturn.getCreatedAt(), saleReturn.getIdempotencyKey(), lines);
    }

    private String toAuditJson(SaleReturn saleReturn) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", saleReturn.getId());
        snapshot.put("saleId", saleReturn.getSaleId());
        snapshot.put("returnNo", saleReturn.getReturnNo());
        snapshot.put("status", saleReturn.getStatus());
        snapshot.put("refundAmount", saleReturn.getRefundAmount());
        snapshot.put("idempotencyKey", saleReturn.getIdempotencyKey());
        return serialize(snapshot);
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize sale return event", exception);
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }

    private Long requiredUserId() {
        return CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("Authenticated user context is required"));
    }

    private record RegisterWarehouseContext(Long warehouseId) {}
}
