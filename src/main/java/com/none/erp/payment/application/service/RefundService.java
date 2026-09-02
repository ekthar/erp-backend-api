package com.none.erp.payment.application.service;

import com.none.erp.payment.application.dto.PaymentDto.PageResult;
import com.none.erp.payment.application.dto.PaymentRefundDto.*;
import com.none.erp.payment.domain.enums.RefundStatus;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.payment.event.PaymentRefundedEvent;
import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

import com.none.erp.payment.domain.validation.RefundValidationPolicy;
@Service
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final RefundRepository refundRepository;
    private final RefundValidationPolicy refundValidationPolicy;
    private final OutboxEventAppender outboxEventAppender;

    public RefundService(RefundRepository refundRepository,
                         RefundValidationPolicy refundValidationPolicy,
                         OutboxEventAppender outboxEventAppender) {
        this.refundRepository = refundRepository;
        this.refundValidationPolicy = refundValidationPolicy;
        this.outboxEventAppender = outboxEventAppender;
    }

    @Transactional
    public RefundResponse createRefund(Long targetOrganizationId, CreateRefundRequest req) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);
        // Validate constraints and calculate refund metadata
        RefundCalculationResult calculation = refundValidationPolicy.validateAndCalculate(req, organizationId);

        Refund refund = new Refund(
                null,
                organizationId,
                req.saleId(),
                req.paymentId(),
                req.refundNo(),
                req.amount(),
                req.reason(),
                RefundStatus.PENDING_AUTHORIZATION.code(),
                req.refundedAt()
        );

        Refund saved = refundRepository.save(refund);
        outboxEventAppender.append(new PaymentRefundedEvent(
                saved.getOrganizationId(), saved.getId(), saved.getSaleId(), saved.getPaymentId(),
                saved.getRefundNo(), saved.getAmount(), saved.getReason(), saved.getStatus(),
                saved.getRefundedAt(), OffsetDateTime.now()));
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

        RefundStatus current = RefundStatus.fromCode(refund.getStatus());
        if (current != RefundStatus.PENDING_AUTHORIZATION) {
            throw new IllegalStateException(
                    "Only a refund pending authorization can be modified (current status: " + current.code() + ")");
        }
        if (req.amount().compareTo(refund.getAmount()) != 0) {
            refundValidationPolicy.validateAmountWithinRemainingCap(req.saleId(), req.paymentId(), req.amount(), organizationId);
        }
        RefundStatus requested = RefundStatus.fromCode(req.status());
        if (requested != current && !current.canTransitionTo(requested)) {
            throw new IllegalStateException(
                    "Refund status cannot transition from " + current.code() + " to " + requested.code());
        }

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
        log.info("Refund {} updated for organization {}", id, organizationId);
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

        RefundStatus current = RefundStatus.fromCode(refund.getStatus());
        RefundStatus next = approved ? RefundStatus.APPROVED : RefundStatus.REJECTED;
        if (!current.canTransitionTo(next)) {
            throw new IllegalStateException(
                    "Refund status cannot transition from " + current.code() + " to " + next.code());
        }

        Refund updated = new Refund(
                id,
                refund.getOrganizationId(),
                refund.getSaleId(),
                refund.getPaymentId(),
                refund.getRefundNo(),
                refund.getAmount(),
                reason,
                next.code(),
                refund.getRefundedAt()
        );

        refundRepository.update(id, updated);
        log.info("Refund {} {} for organization {}", id, approved ? "approved" : "rejected", organizationId);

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