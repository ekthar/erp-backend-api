package com.none.erp.payment.application.service;

import com.none.erp.payment.domain.enums.RefundStatus;
import com.none.erp.payment.domain.model.PaymentTransaction;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.payment.domain.repository.PaymentTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

/**
 * Persists the local outcome of a successful Razorpay refund atomically: the
 * PROCESSED refund status and the provider transaction audit row commit or
 * roll back together. The gateway call itself happens before this runs and
 * must stay outside the transaction.
 */
@Service
public class RazorpayRefundFinalizer {
    private final RefundRepository refundRepository;
    private final PaymentTransactionRepository transactionRepository;

    public RazorpayRefundFinalizer(RefundRepository refundRepository,
                                   PaymentTransactionRepository transactionRepository) {
        this.refundRepository = refundRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public void recordSuccess(Long refundId, Refund approvedRefund, String provider,
                              String providerRefundId, String providerStatus, String refundNo, OffsetDateTime now) {
        refundRepository.update(refundId, new Refund(approvedRefund.getId(), approvedRefund.getOrganizationId(),
                approvedRefund.getSaleId(), approvedRefund.getPaymentId(), approvedRefund.getRefundNo(),
                approvedRefund.getAmount(), approvedRefund.getReason(), RefundStatus.PROCESSED.code(), now));
        transactionRepository.save(new PaymentTransaction(null, approvedRefund.getPaymentId(), provider,
                providerRefundId, refundNo, providerStatus,
                "Razorpay refund created", providerStatus, now, now));
    }
}
