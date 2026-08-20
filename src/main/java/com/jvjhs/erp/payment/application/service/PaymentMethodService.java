package com.jvjhs.erp.payment.application.service;

import com.jvjhs.erp.payment.application.dto.PaymentMethodDto.*;
import com.jvjhs.erp.payment.domain.model.PaymentMethod;
import com.jvjhs.erp.payment.domain.repository.PaymentMethodRepository;
import com.jvjhs.erp.shared.application.dto.PageResponse;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class PaymentMethodService {

    private final PaymentMethodRepository paymentMethodRepository;

    public PaymentMethodService(PaymentMethodRepository paymentMethodRepository) {
        this.paymentMethodRepository = paymentMethodRepository;
    }

    @Transactional
    public PaymentMethodResponse createPaymentMethod(Long organizationId, CreatePaymentMethodRequest req) {
        if (paymentMethodRepository.existsByCode(req.code())) {
            throw new IllegalArgumentException("Payment method with code '" + req.code() + "' already exists.");
        }

        PaymentMethod paymentMethod = new PaymentMethod(
                null,
                organizationId,
                req.code(),
                req.name(),
                req.methodType(),
                req.ledgerAccountId(),
                req.requiresReference(),
                req.isActive(),
                null,
                null
        );

        PaymentMethod saved = paymentMethodRepository.save(paymentMethod);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public PaymentMethodResponse getPaymentMethodById(Long id) {
        return paymentMethodRepository.findById(id)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Payment method not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentMethodResponse> getAllPaymentMethods(int page, int size) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElseThrow(
                () -> new IllegalArgumentException("Organization not found: ")
        );

        int offset = page * size;
        long totalElements = paymentMethodRepository.count(organizationId);
        List<PaymentMethodResponse> list = paymentMethodRepository.findAll(offset, size).stream()
                .map(this::mapToResponse)
                .toList();
        return PageResponse.of(list, page, size, totalElements);
    }

    @Transactional
    public PaymentMethodResponse updatePaymentMethod(Long id, Long organizationId, UpdatePaymentMethodRequest req) {
        PaymentMethod existing = paymentMethodRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Payment method not found with ID: " + id));

        if (!existing.getCode().equalsIgnoreCase(req.code()) && paymentMethodRepository.existsByCode(req.code())) {
            throw new IllegalArgumentException("Payment method code '" + req.code() + "' is already in use.");
        }

        PaymentMethod updated = new PaymentMethod(
                id,
                organizationId,
                req.code(),
                req.name(),
                req.methodType(),
                req.ledgerAccountId(),
                req.requiresReference(),
                req.isActive(),
                existing.getCreatedAt(),
                null
        );

        paymentMethodRepository.update(id, updated);
        return getPaymentMethodById(id);
    }

    @Transactional
    public void deletePaymentMethod(Long id) {
        paymentMethodRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Payment method not found with ID: " + id));

        paymentMethodRepository.deleteById(id);
    }

    private PaymentMethodResponse mapToResponse(PaymentMethod pm) {
        return new PaymentMethodResponse(
                pm.getId(),
                pm.getOrganizationId(),
                pm.getCode(),
                pm.getName(),
                pm.getMethodType(),
                pm.getLedgerAccountId(),
                pm.getRequiresReference(),
                pm.getIsActive(),
                pm.getCreatedAt(),
                pm.getUpdatedAt()
        );
    }
}