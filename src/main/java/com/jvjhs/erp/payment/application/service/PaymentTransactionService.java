package com.jvjhs.erp.payment.application.service;

import com.jvjhs.erp.payment.application.dto.PaymentDto.PageResult;
import com.jvjhs.erp.payment.application.dto.PaymentTransactionDto.*;
import com.jvjhs.erp.payment.domain.model.PaymentTransaction;
import com.jvjhs.erp.payment.domain.repository.PaymentRepository;
import com.jvjhs.erp.payment.domain.repository.PaymentTransactionRepository;
import com.jvjhs.erp.shared.application.dto.PageResponse;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class PaymentTransactionService {

    private final PaymentTransactionRepository transactionRepository;
    private final PaymentRepository paymentRepository;

    public PaymentTransactionService(
            PaymentTransactionRepository transactionRepository,
            PaymentRepository paymentRepository) {
        this.transactionRepository = transactionRepository;
        this.paymentRepository = paymentRepository;
    }

    @Transactional
    public PaymentTransactionResponse createTransaction(Long paymentId, Long targetOrganizationId, CreatePaymentTransactionRequest req) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);
        // Verify payment existence within the authorized tenant context
        paymentRepository.findByIdAndOrganizationId(paymentId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Payment record not found with ID: " + paymentId));

        PaymentTransaction transaction = new PaymentTransaction(
                null,
                paymentId,
                req.provider(),
                req.providerTransactionId(),
                req.requestId(),
                req.responseCode(),
                req.responseMessage(),
                req.status(),
                req.processedAt(),
                OffsetDateTime.now()
        );

        PaymentTransaction saved = transactionRepository.save(transaction);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public PaymentTransactionResponse getTransactionById(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return transactionRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Payment transaction log not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public List<PaymentTransactionResponse> getTransactionsByPaymentId(Long paymentId) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return transactionRepository.findByPaymentIdAndOrganizationId(paymentId, organizationId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentTransactionResponse> getAllTransactions(String search, int page, int size) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        int offset = page * size;
        PageResult<PaymentTransaction> pageResult = transactionRepository.findAllWithSearch(organizationId, search, offset, size);

        List<PaymentTransactionResponse> list = pageResult.content().stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(list, page, size, pageResult.totalElements());
    }

    private PaymentTransactionResponse mapToResponse(PaymentTransaction tx) {
        return new PaymentTransactionResponse(
                tx.getId(),
                tx.getPaymentId(),
                tx.getProvider(),
                tx.getProviderTransactionId(),
                tx.getRequestId(),
                tx.getResponseCode(),
                tx.getResponseMessage(),
                tx.getStatus(),
                tx.getProcessedAt(),
                tx.getCreatedAt()
        );
    }
}