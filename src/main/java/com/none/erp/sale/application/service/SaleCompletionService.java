package com.none.erp.sale.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleStatus;
import com.none.erp.sale.domain.repository.SaleOutboxRepository;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.shared.domain.status.StatusTransitions;
import com.none.erp.shared.event.DomainEventPublisher;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import com.none.erp.shared.domain.type.ActionType;

/**
 * Single responsibility: finalizes a sale — payment capture with idempotency, payment
 * failure state handling, reservation consumption, the DRAFT to COMPLETED status
 * transition, and the post-completion side effects (sale outbox event, in-process
 * domain event, audit record). Sale creation/drafting stays in {@link SaleService}.
 */
@Service
public class SaleCompletionService {

    private final SaleRepository saleRepository;
    private final SaleOutboxRepository outboxRepository;
    private final SaleStockService stockService;
    private final SaleValidationService validationService;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<SalePaymentPort> paymentPortProvider;
    private final SaleFailureStateService saleFailureStateService;
    private final DomainEventPublisher domainEventPublisher;

    public SaleCompletionService(
            SaleRepository saleRepository,
            SaleOutboxRepository outboxRepository,
            SaleStockService stockService,
            SaleValidationService validationService,
            AuditLogWriter auditLogWriter,
            ObjectMapper objectMapper,
            ObjectProvider<SalePaymentPort> paymentPortProvider,
            SaleFailureStateService saleFailureStateService,
            DomainEventPublisher domainEventPublisher) {
        this.saleRepository = saleRepository;
        this.outboxRepository = outboxRepository;
        this.stockService = stockService;
        this.validationService = validationService;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
        this.paymentPortProvider = paymentPortProvider;
        this.saleFailureStateService = saleFailureStateService;
        this.domainEventPublisher = domainEventPublisher;
    }

    @Transactional
    public SaleDto.CompletionResponse complete(Long id, SaleDto.CompletionRequest request) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        Sale sale = saleRepository.findById(id, organizationId).orElseThrow(() -> new SaleExceptions.NotFound(id));
        SaleStatus currentStatus = SaleStatus.fromCode(sale.getStatus());
        if (currentStatus == SaleStatus.COMPLETED) {
            SalePaymentPort paymentPort = paymentPortProvider.getIfAvailable();
            if (paymentPort != null) {
                var previousCapture = paymentPort.findCapture(organizationId, sale.getId(), completionKey(sale));
                if (previousCapture.isPresent()) {
                    SalePaymentPort.PaymentCaptureResult result = previousCapture.get();
                    return new SaleDto.CompletionResponse(SaleResponseMapper.toResponse(sale),
                            result.tenderedAmount(), result.changeAmount());
                }
            }
            return new SaleDto.CompletionResponse(SaleResponseMapper.toResponse(sale), sale.getGrandTotal(),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }
        StatusTransitions.require(currentStatus, SaleStatus.COMPLETED,
                () -> new SaleExceptions.InvalidState(id, sale.getStatus()));
        RegisterSession session = validationService.validateSession(sale.getStoreId(), sale.getRegisterId(),
                sale.getRegisterSessionId(), sale.getBusinessDate());
        Long warehouseId = validationService.requireWarehouseId(session);
        validationService.validateStoredPrices(sale, organizationId);
        validationService.validatePaymentTotal(sale.getGrandTotal(), request.payments());

        SalePaymentPort paymentPort = paymentPortProvider.getIfAvailable();
        if (paymentPort == null) {
            throw new IllegalStateException("Payment integration is not configured for sale completion");
        }
        PaymentSettlement settlement = preparePaymentSettlement(
                organizationId, sale.getGrandTotal(), request.payments(), paymentPort, userId);
        SalePaymentPort.PaymentCaptureResult captured;
        var previousCapture = paymentPort.findCapture(organizationId, sale.getId(), completionKey(sale));
        if (previousCapture.isPresent()) {
            captured = previousCapture.get();
            if (!settlementMatches(captured, settlement)) {
                throw new SaleExceptions.Conflict("Completion idempotency key was already used with different payment totals");
            }
        } else {
            try {
                captured = paymentPort.capture(
                        organizationId, sale.getId(), sale.getCurrency(), sale.getGrandTotal(),
                        completionKey(sale), settlement.tenderedAmount(),
                        settlement.changeAmount(), settlement.appliedAllocations());
            } catch (RuntimeException exception) {
                String message = exception.getMessage() == null ? "Payment capture failed" : exception.getMessage();
                saleFailureStateService.markPaymentFailed(sale, organizationId, userId, request.expectedVersion(), message);
                throw new SaleExceptions.PaymentFailed(message);
            }
        }
        if (captured == null || !captured.successful()) {
            String message = captured == null ? "Payment capture failed" : captured.message();
            saleFailureStateService.markPaymentFailed(sale, organizationId, userId, request.expectedVersion(), message);
            throw new SaleExceptions.PaymentFailed(message);
        }
        if (!settlementMatches(captured, settlement)) {
            String message = "Payment capture settlement does not reconcile with the sale";
            saleFailureStateService.markPaymentFailed(sale, organizationId, userId, request.expectedVersion(), message);
            throw new SaleExceptions.PaymentFailed(message);
        }

        stockService.consumeReserved(warehouseId, sale);
        Sale completed = saleRepository.updateStatus(
                        sale.getId(), organizationId, SaleStatus.COMPLETED.code(), request.expectedVersion(), OffsetDateTime.now())
                .orElseThrow(() -> new SaleExceptions.VersionConflict(id));
        outboxRepository.append(organizationId, "SALE", completed.getId(), "SALE_COMPLETED", 1,
                SaleEventMapper.toSaleEventJson(completed, objectMapper), completed.getSoldAt());
        domainEventPublisher.publish(SaleEventMapper.toSaleCompletedEvent(completed));
        auditLogWriter.write(organizationId, userId, "SALE", id, ActionType.COMPLETE.name(),
                SaleEventMapper.toAuditJson(sale, objectMapper), SaleEventMapper.toAuditJson(completed, objectMapper));
        return new SaleDto.CompletionResponse(SaleResponseMapper.toResponse(completed),
                settlement.tenderedAmount(), settlement.changeAmount());
    }

    private String completionKey(Sale sale) {
        return "sale-completion:" + sale.getId();
    }

    private boolean settlementMatches(SalePaymentPort.PaymentCaptureResult captured,
                                      PaymentSettlement settlement) {
        return captured.tenderedAmount() != null
                && captured.appliedAmount() != null
                && captured.changeAmount() != null
                && captured.tenderedAmount().compareTo(settlement.tenderedAmount()) == 0
                && captured.appliedAmount().compareTo(settlement.appliedAllocations().stream()
                        .map(SalePaymentPort.PaymentAllocation::amount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)) == 0
                && captured.changeAmount().compareTo(settlement.changeAmount()) == 0;
    }

    private PaymentSettlement preparePaymentSettlement(Long organizationId, BigDecimal grandTotal,
                                                        List<SaleDto.PaymentAllocationRequest> payments,
                                                        SalePaymentPort paymentPort, Long userId) {
        BigDecimal remaining = grandTotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal tendered = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal change = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        List<SalePaymentPort.PaymentAllocation> applied = new ArrayList<>();

        for (SaleDto.PaymentAllocationRequest payment : payments) {
            BigDecimal amount = payment.amount().setScale(2, RoundingMode.HALF_UP);
            tendered = tendered.add(amount);
            String methodType = paymentPort.paymentMethodType(organizationId, payment.paymentMethodId());
            if (methodType == null || methodType.isBlank()) {
                throw new SaleExceptions.Conflict("Payment method is not active for the organization");
            }
            BigDecimal appliedAmount = amount.min(remaining);
            BigDecimal excess = amount.subtract(appliedAmount).setScale(2, RoundingMode.HALF_UP);
            if (excess.signum() > 0 && !"CASH".equalsIgnoreCase(methodType)) {
                throw new SaleExceptions.Conflict("Non-cash payments cannot exceed the remaining sale balance");
            }
            if (appliedAmount.signum() > 0) {
                applied.add(new SalePaymentPort.PaymentAllocation(
                        payment.paymentMethodId(), appliedAmount, payment.referenceNo(),
                        payment.authorizationCode(), normalize(payment.status()), payment.paidAt(),
                        payment.receivedBy() == null ? userId : payment.receivedBy()));
            }
            remaining = remaining.subtract(appliedAmount).setScale(2, RoundingMode.HALF_UP);
            change = change.add(excess).setScale(2, RoundingMode.HALF_UP);
        }
        if (remaining.signum() > 0) {
            throw new SaleExceptions.Conflict("Payment allocations must cover sale grand total");
        }
        BigDecimal appliedAmount = applied.stream().map(SalePaymentPort.PaymentAllocation::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        return new PaymentSettlement(List.copyOf(applied), tendered, appliedAmount, change);
    }

    private String normalize(String value) {
        return value.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long requiredUserId() {
        return CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("Authenticated user context is required"));
    }

    private record PaymentSettlement(List<SalePaymentPort.PaymentAllocation> appliedAllocations,
                                     BigDecimal tenderedAmount, BigDecimal appliedAmount,
                                     BigDecimal changeAmount) {}
}
