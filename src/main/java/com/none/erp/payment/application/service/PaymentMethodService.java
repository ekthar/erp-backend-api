package com.none.erp.payment.application.service;

import com.none.erp.payment.application.dto.PaymentMethodDto.*;
import com.none.erp.payment.domain.model.PaymentMethod;
import com.none.erp.payment.domain.repository.PaymentMethodRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

import static java.time.OffsetDateTime.now;

@Service
public class PaymentMethodService {

    private final PaymentMethodRepository paymentMethodRepository;

    public PaymentMethodService(PaymentMethodRepository paymentMethodRepository) {
        this.paymentMethodRepository = paymentMethodRepository;
    }

    @Transactional
    public PaymentMethodResponse createPaymentMethod(Long targetOrganizationId, CreatePaymentMethodRequest req) {
        if (paymentMethodRepository.existsByCode(req.code())) {
            throw new IllegalArgumentException("Payment method with code '" + req.code() + "' already exists.");
        }
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);

        PaymentMethod paymentMethod = new PaymentMethod(
                null,
                organizationId,
                req.code(),
                req.name(),
                req.methodType(),
                req.ledgerAccountId(),
                req.requiresReference(),
                req.isActive(),
                OffsetDateTime.now(),
                null,
                CurrentUserContext.getCurrentUserId().orElse(null),
                CurrentUserContext.getCurrentUserId().orElse(null)
        );

        PaymentMethod saved = paymentMethodRepository.save(paymentMethod);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public PaymentMethodResponse getPaymentMethodById(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return paymentMethodRepository.findById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Payment method not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentMethodResponse> getAllPaymentMethods(int page, int size) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();

        int offset = page * size;
        long totalElements = paymentMethodRepository.count(organizationId);
        List<PaymentMethodResponse> list = paymentMethodRepository.findAll(organizationId, offset, size).stream()
                .map(this::mapToResponse)
                .toList();
        return PageResponse.of(list, page, size, totalElements);
    }

    @Transactional
    public PaymentMethodResponse updatePaymentMethod(Long id, UpdatePaymentMethodRequest req) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        PaymentMethod existing = paymentMethodRepository.findById(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Payment method not found with ID: " + id));

        if (!existing.getCode().equalsIgnoreCase(req.code()) && paymentMethodRepository.existsByCode(req.code())) {
            throw new IllegalArgumentException("Payment method code '" + req.code() + "' is already in use.");
        }

        PaymentMethod updated = new PaymentMethod(
                id,
                existing.getOrganizationId(),
                req.code(),
                req.name(),
                req.methodType(),
                req.ledgerAccountId(),
                req.requiresReference(),
                req.isActive(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                CurrentUserContext.getCurrentUserId().orElse(null)
        );

        paymentMethodRepository.update(id, updated);
        return getPaymentMethodById(id);
    }

    @Transactional
    public void deletePaymentMethod(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        paymentMethodRepository.findById(id, organizationId)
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