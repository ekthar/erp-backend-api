package com.jvjhs.erp.payment.application.service;

import com.jvjhs.erp.payment.application.dto.PaymentDto.*;
import com.jvjhs.erp.payment.domain.model.Payment;
import com.jvjhs.erp.payment.domain.repository.PaymentRepository;
import com.jvjhs.erp.shared.application.dto.PageResponse;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;

    public PaymentService(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @Transactional
    public PaymentResponse createPayment(Long targetOrganizationId, CreatePaymentRequest req) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);
        Payment payment = new Payment(
                null,
                organizationId,
                req.saleId(),
                req.paymentMethodId(),
                req.amount(),
                req.currency(),
                req.referenceNo(),
                req.authorizationCode(),
                req.status(),
                req.paidAt(),
                req.receivedBy(),
                null
        );

        Payment saved = paymentRepository.save(payment);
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

    @Transactional
    public PaymentResponse updatePayment(Long id, UpdatePaymentRequest req) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Payment existing = paymentRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Payment record not found with ID: " + id));

        Payment updated = new Payment(
                id,
                existing.getOrganizationId(),
                req.saleId(),
                req.paymentMethodId(),
                req.amount(),
                req.currency(),
                req.referenceNo(),
                req.authorizationCode(),
                req.status(),
                req.paidAt(),
                req.receivedBy(),
                existing.getCreatedAt()
        );

        paymentRepository.update(id, updated);
        return getPaymentById(id);
    }

    @Transactional
    public void deletePayment(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        paymentRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Payment record not found with ID: " + id));

        paymentRepository.deleteById(id);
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
                p.getCreatedAt()
        );
    }
}