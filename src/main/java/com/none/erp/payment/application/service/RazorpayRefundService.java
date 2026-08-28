package com.none.erp.payment.application.service;

import com.none.erp.payment.domain.enums.RefundStatus;
import com.none.erp.payment.domain.model.Payment;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository;
import com.none.erp.payment.domain.repository.PaymentMethodRepository;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;

@Service
public class RazorpayRefundService {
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
        try {
            RazorpayGatewayPort.RefundResult result = gateway.createRefund(
                    order.providerPaymentId(), refund.getAmount(), refund.getRefundNo());
            // Single atomic local write: PROCESSED status and the provider
            // transaction audit row commit or roll back together.
            finalizer.recordSuccess(refundId, refund, PROVIDER,
                    result.refundId(), result.status(), refund.getRefundNo(), now);
        } catch (RuntimeException exception) {
            refundRepository.update(refundId, withStatus(refund, RefundStatus.FAILED.code(), OffsetDateTime.now()));
            throw exception;
        }
    }

    private Refund withStatus(Refund refund, String status, OffsetDateTime refundedAt) {
        return new Refund(refund.getId(), refund.getOrganizationId(),
                refund.getSaleId(), refund.getPaymentId(), refund.getRefundNo(), refund.getAmount(),
                refund.getReason(), status, refundedAt);
    }
}
