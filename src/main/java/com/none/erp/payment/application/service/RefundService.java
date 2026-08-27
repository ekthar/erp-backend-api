package com.none.erp.payment.application.service;

import com.none.erp.payment.application.dto.PaymentDto.PageResult;
import com.none.erp.payment.application.dto.PaymentRefundDto.*;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import com.none.erp.payment.domain.validation.RefundValidationPolicy;
@Service
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final RefundRepository refundRepository;
    private final RefundValidationPolicy refundValidationPolicy;
    private final PaymentGatewayService paymentGatewayService;

    public RefundService(RefundRepository refundRepository,
                         RefundValidationPolicy refundValidationPolicy,
                         PaymentGatewayService paymentGatewayService) {
        this.refundRepository = refundRepository;
        this.refundValidationPolicy = refundValidationPolicy;
        this.paymentGatewayService = paymentGatewayService;
    }

    @Transactional
    public RefundResponse createRefund(Long targetOrganizationId, CreateRefundRequest req) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);
        // Validate constraints and calculate refund metadata
        RefundCalculationResult calculation = refundValidationPolicy.validateAndCalculate(req);

        Refund refund = new Refund(
                null,
                organizationId,
                req.saleId(),
                req.paymentId(),
                req.refundNo(),
                req.amount(),
                req.reason(),
                RefundStatus.PENDING_AUTHORIZATION.name(),
                req.refundedAt()
        );

        Refund saved = refundRepository.save(refund);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public RefundResponse getRefundById(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return refundRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Refund record not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public List<RefundResponse> getRefundsBySaleId(Long saleId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return refundRepository.findBySaleIdAndOrganizationId(saleId, organizationId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RefundResponse> getRefundsByPaymentId(Long paymentId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return refundRepository.findByPaymentIdAndOrganizationId(paymentId, organizationId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<RefundResponse> getAllRefunds(String search, int page, int size) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        int offset = page * size;
        PageResult<Refund> pageResult = refundRepository.findAllWithSearch(organizationId, search, offset, size);

        List<RefundResponse> list = pageResult.content().stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(list, page, size, pageResult.totalElements());
    }

    @Transactional
    public RefundResponse updateRefund(Long id, UpdateRefundRequest req) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Refund refund = refundRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Refund record not found with ID: " + id));

        Refund updated = new Refund(
                id,
                refund.getOrganizationId(),
                req.saleId(),
                req.paymentId(),
                req.refundNo(),
                req.amount(),
                req.reason(),
                req.status(),
                req.refundedAt()
        );

        refundRepository.update(id, updated);
        return getRefundById(id);
    }

    @Transactional
    public void deleteRefund(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        refundRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Refund record not found with ID: " + id));

        refundRepository.deleteById(id);
    }

    @Transactional
    public RefundResponse authorize(Long id, boolean approved, String reason){
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Refund refund = refundRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Refund record not found with ID: " + id));

        Refund updated = new Refund(
                id,
                refund.getOrganizationId(),
                refund.getSaleId(),
                refund.getPaymentId(),
                refund.getRefundNo(),
                refund.getAmount(),
                reason,
                approved ? RefundStatus.APPROVED.name() : RefundStatus.REJECTED.name(),
                refund.getRefundedAt()
        );

        refundRepository.update(id, updated);

        if (approved && updated.getPaymentId() != null) {
            try {
                paymentGatewayService.initiateGatewayRefund(
                                updated.getPaymentId(), updated.getAmount(), updated.getRefundNo(), reason)
                        .ifPresent(gatewayRefundId -> refundRepository.updateGatewayRefundId(id, gatewayRefundId));
            } catch (RuntimeException exception) {
                // A gateway outage must not lose the approval; manual follow-up applies.
                log.warn("Gateway refund could not be initiated for refund {}; manual follow-up required", id, exception);
            }
        }

        return getRefundById(id);
    }

    private RefundResponse mapToResponse(Refund r) {
        return new RefundResponse(
                r.getId(),
                r.getOrganizationId(),
                r.getSaleId(),
                r.getPaymentId(),
                r.getRefundNo(),
                r.getAmount(),
                r.getReason(),
                r.getStatus(),
                r.getRefundedAt()
        );
    }
}