package com.none.erp.payment.application.service;

import com.none.erp.payment.domain.model.Payment;
import com.none.erp.payment.domain.model.PaymentTransaction;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository;
import com.none.erp.payment.domain.repository.PaymentMethodRepository;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.domain.repository.PaymentTransactionRepository;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Service
public class RazorpayRefundService {
    private static final String PROVIDER = "RAZORPAY";
    private final RefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final PaymentGatewayOrderRepository orderRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final ObjectProvider<RazorpayGatewayPort> gatewayProvider;

    public RazorpayRefundService(RefundRepository refundRepository,
                                 PaymentRepository paymentRepository,
                                 PaymentMethodRepository paymentMethodRepository,
                                 PaymentGatewayOrderRepository orderRepository,
                                 PaymentTransactionRepository transactionRepository,
                                 ObjectProvider<RazorpayGatewayPort> gatewayProvider) {
        this.refundRepository = refundRepository;
        this.paymentRepository = paymentRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.orderRepository = orderRepository;
        this.transactionRepository = transactionRepository;
        this.gatewayProvider = gatewayProvider;
    }

    @Transactional
    public void processApprovedRefund(Long refundId) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(() -> new IllegalArgumentException("Organization context is required"));
        Refund refund = refundRepository.findByIdAndOrganizationId(refundId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Refund not found"));
        if ("PROCESSED".equalsIgnoreCase(refund.getStatus())) return;
        if (!"APPROVED".equalsIgnoreCase(refund.getStatus())) {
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
        RazorpayGatewayPort.RefundResult result = gateway.createRefund(
                order.providerPaymentId(), refund.getAmount(), refund.getRefundNo());
        OffsetDateTime now = OffsetDateTime.now();
        refundRepository.update(refundId, new Refund(refund.getId(), refund.getOrganizationId(),
                refund.getSaleId(), refund.getPaymentId(), refund.getRefundNo(), refund.getAmount(),
                refund.getReason(), "PROCESSED", now));
        transactionRepository.save(new PaymentTransaction(null, refund.getPaymentId(), PROVIDER,
                result.refundId(), refund.getRefundNo(), result.status(),
                "Razorpay refund created", result.status(), now, now));
    }
}
