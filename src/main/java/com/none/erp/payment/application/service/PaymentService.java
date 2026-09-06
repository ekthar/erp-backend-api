package com.none.erp.payment.application.service;

import com.none.erp.payment.application.dto.PaymentDto.*;
import com.none.erp.payment.domain.enums.PaymentStatus;
import com.none.erp.payment.domain.model.Payment;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.payment.event.PaymentCapturedEvent;
import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.domain.status.StatusTransitions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final SaleRepository saleRepository;
    private final OutboxEventAppender outboxEventAppender;

    public PaymentService(PaymentRepository paymentRepository,
                          RefundRepository refundRepository,
                          SaleRepository saleRepository,
                          OutboxEventAppender outboxEventAppender) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.saleRepository = saleRepository;
        this.outboxEventAppender = outboxEventAppender;
    }

    @Transactional
    public PaymentResponse createPayment(Long targetOrganizationId, CreatePaymentRequest req) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);

        // Idempotent replay: a retried request with the same client key returns the original
        // payment instead of inserting a duplicate.
        String idempotencyKey = req.idempotencyKey() == null || req.idempotencyKey().isBlank()
                ? null : req.idempotencyKey().trim();
        if (idempotencyKey != null) {
            var existing = paymentRepository.findByIdempotencyKey(organizationId, idempotencyKey);
            if (existing.isPresent()) {
                return mapToResponse(existing.get());
            }
        }

        // The sale must exist inside the caller's organization — a cross-tenant saleId is
        // indistinguishable from a missing one.
        requireSaleInOrganization(organizationId, req.saleId());

        // The client never chooses the initial state: every payment starts as PENDING and can
        // only move through the lifecycle afterwards. PaymentCapturedEvent is deliberately NOT
        // emitted here — no money has been captured yet.
        Payment payment = new Payment(
                null,
                organizationId,
                req.saleId(),
                req.paymentMethodId(),
                req.amount(),
                req.currency(),
                req.referenceNo(),
                req.authorizationCode(),
                PaymentStatus.PENDING.name(),
                req.paidAt(),
                req.receivedBy(),
                null,
                idempotencyKey,
                0L
        );

        Payment saved = paymentRepository.save(payment);
        log.info("Payment {} created for sale {} (organization {}) with status {}",
                saved.getId(), saved.getSaleId(), organizationId, saved.getStatus());
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentById(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return paymentRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Payment record not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentsBySaleId(Long saleId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return paymentRepository.findBySaleIdAndOrganizationId(saleId, organizationId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> getAllPayments(String search, int page, int size) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        int offset = page * size;
        PageResult<Payment> pageResult = paymentRepository.findAllWithSearch(organizationId, search, offset, size);

        List<PaymentResponse> list = pageResult.content().stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(list, page, size, pageResult.totalElements());
    }

    /**
     * Keyset (cursor) variant of {@link #getAllPayments}: when {@code afterId} is supplied,
     * payments with {@code id < afterId} are returned ordered by {@code id DESC} without a
     * COUNT or OFFSET. The response keeps the {@link PageResponse} shape but carries
     * {@code totalElements = -1} ({@code totalPages = 0}) — a documented sentinel for
     * "unknown totals" in cursor mode. The page/size path is untouched.
     */
    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> getAllPayments(String search, Long afterId, int size) {
        com.none.erp.shared.infrastructure.validator.PageRequestValidator.validate(0, size);
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        List<Payment> payments = paymentRepository.findAllWithSearchAfter(organizationId, search, afterId, size);
        List<PaymentResponse> list = payments.stream()
                .map(this::mapToResponse)
                .toList();
        return PageResponse.of(list, 0, size, -1);
    }

    @Transactional
    public PaymentResponse updatePayment(Long id, UpdatePaymentRequest req) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Payment existing = paymentRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Payment record not found with ID: " + id));

        // Re-validate org ownership when the sale reference changes: a payment may never be
        // repointed at another organization's sale.
        if (req.saleId() != null && !req.saleId().equals(existing.getSaleId())) {
            requireSaleInOrganization(organizationId, req.saleId());
        }

        PaymentStatus current = PaymentStatus.fromCode(existing.getStatus());
        PaymentStatus target = PaymentStatus.fromCode(req.status());
        StatusTransitions.require(current, target,
                () -> new IllegalStateException("Payment " + id + " cannot transition from "
                        + current.name() + " to " + target.name()));

        Payment updated = new Payment(
                id,
                existing.getOrganizationId(),
                req.saleId(),
                req.paymentMethodId(),
                req.amount(),
                req.currency(),
                req.referenceNo(),
                req.authorizationCode(),
                target.name(),
                req.paidAt(),
                req.receivedBy(),
                existing.getCreatedAt(),
                existing.getIdempotencyKey(),
                existing.getVersion()
        );

        Payment saved = paymentRepository.update(id, updated, req.expectedVersion())
                .orElseThrow(() -> new IllegalStateException(
                        "Payment " + id + " was modified concurrently; retry with the current version"));

        // Only money that actually moved fans out to downstream accounting: a transition into
        // a captured-class status emits the event, already-captured states do not re-emit.
        if (target.isCaptured() && !current.isCaptured()) {
            outboxEventAppender.append(new PaymentCapturedEvent(
                    saved.getOrganizationId(), saved.getId(), saved.getSaleId(), saved.getPaymentMethodId(),
                    saved.getAmount(), saved.getCurrency(), saved.getReferenceNo(), saved.getStatus(),
                    saved.getPaidAt(), OffsetDateTime.now()));
        }
        return mapToResponse(saved);
    }

    @Transactional
    public void deletePayment(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Payment existing = paymentRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Payment record not found with ID: " + id));

        if (!refundRepository.findByPaymentIdAndOrganizationId(id, organizationId).isEmpty()) {
            throw new IllegalStateException(
                    "Payment " + id + " has refunds recorded against it and cannot be deleted");
        }

        paymentRepository.deleteById(id);
        log.info("Payment {} (sale {}, status {}) deleted by organization {}",
                id, existing.getSaleId(), existing.getStatus(), organizationId);
    }

    private void requireSaleInOrganization(Long organizationId, Long saleId) {
        Sale sale = saleRepository.findById(saleId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Sale not found with ID: " + saleId));
        if (!organizationId.equals(sale.getOrganizationId())) {
            throw new IllegalArgumentException("Sale not found with ID: " + saleId);
        }
    }

    private PaymentResponse mapToResponse(Payment p) {
        return new PaymentResponse(
                p.getId(),
                p.getOrganizationId(),
                p.getSaleId(),
                p.getPaymentMethodId(),
                p.getAmount(),
                p.getCurrency(),
                p.getReferenceNo(),
                p.getAuthorizationCode(),
                p.getStatus(),
                p.getPaidAt(),
                p.getReceivedBy(),
                p.getCreatedAt(),
                p.getIdempotencyKey(),
                p.getVersion()
        );
    }
}
