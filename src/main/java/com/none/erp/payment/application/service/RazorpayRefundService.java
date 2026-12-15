package com.none.erp.payment.application.service;

import com.none.erp.payment.domain.enums.RefundStatus;
import com.none.erp.payment.domain.model.Payment;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository;
import com.none.erp.payment.domain.repository.PaymentMethodRepository;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.razorpay.RazorpayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;

@Service
public class RazorpayRefundService {
    private static final Logger log = LoggerFactory.getLogger(RazorpayRefundService.class);
    private static final String PROVIDER = "RAZORPAY";
    private final RefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final PaymentGatewayOrderRepository orderRepository;
    private final RazorpayRefundFinalizer finalizer;
    private final ObjectProvider<RazorpayGatewayPort> gatewayProvider;

    public RazorpayRefundService(RefundRepository refundRepository,
                                 PaymentRepository paymentRepository,
                                 PaymentMethodRepository paymentMethodRepository,
                                 PaymentGatewayOrderRepository orderRepository,
                                 RazorpayRefundFinalizer finalizer,
                                 ObjectProvider<RazorpayGatewayPort> gatewayProvider) {
        this.refundRepository = refundRepository;
        this.paymentRepository = paymentRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.orderRepository = orderRepository;
        this.finalizer = finalizer;
        this.gatewayProvider = gatewayProvider;
    }

    // Deliberately NOT one big transaction: the APPROVED -> PROCESSING claim
    // commits in its own transaction BEFORE the provider is called, so two
    // concurrent requests can never both reach createRefund (double spend),
    // and a crash after the provider call leaves a visible PROCESSING row for
    // ops instead of silently reverting to APPROVED.
    public void processApprovedRefund(Long refundId) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(() -> new IllegalArgumentException("Organization context is required"));
        Refund refund = refundRepository.findByIdAndOrganizationId(refundId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Refund not found"));
        RefundStatus currentStatus = RefundStatus.fromCode(refund.getStatus());
        if (currentStatus == RefundStatus.PROCESSED) return;
        if (currentStatus == RefundStatus.PROCESSING) {
            throw new IllegalStateException("Refund is already being processed");
        }
        if (currentStatus != RefundStatus.APPROVED) {
            throw new IllegalStateException("Only an approved refund can be sent to Razorpay");
        }
        if (refund.getPaymentId() == null) {
            throw new IllegalStateException("Razorpay refund requires a payment reference");
        }
        Payment payment = paymentRepository.findByIdAndOrganizationId(refund.getPaymentId(), organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
        var method = paymentMethodRepository.findById(payment.getPaymentMethodId(), organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Payment method not found"));
        if (!PROVIDER.equalsIgnoreCase(method.getMethodType())) {
            throw new IllegalStateException("Payment is not linked to Razorpay");
        }
        var order = orderRepository.findLatestBySaleId(organizationId, PROVIDER, refund.getSaleId())
                .filter(value -> payment.getReferenceNo() != null
                        && payment.getReferenceNo().equals(value.providerPaymentId()))
                .orElseThrow(() -> new IllegalStateException("Verified Razorpay payment order was not found"));
        RazorpayGatewayPort gateway = gatewayProvider.getIfAvailable();
        if (gateway == null) throw new IllegalStateException("Razorpay payment gateway is not enabled");
        if (!refundRepository.claimApprovedForProcessing(refundId, organizationId)) {
            throw new IllegalStateException("Refund was concurrently claimed for processing elsewhere");
        }
        OffsetDateTime now = OffsetDateTime.now();
        RazorpayGatewayPort.RefundResult result;
        try {
            result = gateway.createRefund(
                    order.providerPaymentId(), refund.getAmount(), refund.getRefundNo());
        } catch (RuntimeException gatewayFailure) {
            markGatewayFailure(refundId, refund, gatewayFailure);
            throw gatewayFailure;
        }
        // Single atomic local write: PROCESSED status and the provider
        // transaction audit row commit or roll back together.
        try {
            finalizer.recordSuccess(refundId, refund, PROVIDER,
                    result.refundId(), result.status(), refund.getRefundNo(), now);
        } catch (RuntimeException persistenceFailure) {
            // The provider already executed the refund. Marking FAILED here would drop the
            // amount out of the refund cap and invite a double refund, so the row stays in
            // its claimed PROCESSING state for operator reconciliation.
            log.error("Razorpay refund {} succeeded at the provider (provider refund id {}) but local "
                    + "persistence failed; manual reconciliation required", refundId, result.refundId(),
                    persistenceFailure);
            throw persistenceFailure;
        }
    }

    private void markGatewayFailure(Long refundId, Refund refund, RuntimeException exception) {
        if (isDefinitiveProviderRejection(exception)) {
            refundRepository.update(refundId, withStatusAndReason(refund, RefundStatus.FAILED.code(),
                    "Refund rejected by Razorpay: " + exception.getMessage(), OffsetDateTime.now()));
            log.warn("Razorpay refund {} was definitively rejected by the provider and is marked FAILED", refundId);
            return;
        }
        // Uncertain outcome (timeout, network failure, unknown provider state): the refund may
        // still have been created at Razorpay. Keep it PROCESSING so the amount remains inside
        // the refund cap and an operator can reconcile or retry instead of the row vanishing.
        refundRepository.update(refundId, withStatusAndReason(refund, RefundStatus.PROCESSING.code(),
                "Razorpay refund outcome uncertain, pending operator reconciliation: " + exception.getMessage(),
                null));
        log.warn("Razorpay refund {} left in PROCESSING after an uncertain gateway failure; "
                + "reconciliation required", refundId, exception);
    }

    /**
     * A definitive rejection means Razorpay confirmed the refund was NOT created: a local
     * validation error before the call, or a 4xx-style provider response. Timeouts, network
     * errors and 5xx responses are deliberately treated as uncertain.
     */
    private boolean isDefinitiveProviderRejection(RuntimeException exception) {
        if (exception instanceof IllegalArgumentException) {
            return true;
        }
        Throwable cause = exception.getCause();
        while (cause != null) {
            if (cause instanceof RazorpayException razorpayFailure) {
                Integer statusCode = razorpayFailure.getStatusCode();
                return statusCode != null && statusCode >= 400 && statusCode < 500;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private Refund withStatusAndReason(Refund refund, String status, String reason, OffsetDateTime refundedAt) {
        return new Refund(refund.getId(), refund.getOrganizationId(),
                refund.getSaleId(), refund.getPaymentId(), refund.getRefundNo(), refund.getAmount(),
                reason, status, refundedAt);
    }
}
