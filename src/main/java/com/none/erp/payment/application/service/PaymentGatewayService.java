package com.none.erp.payment.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.payment.application.dto.PaymentGatewayDto.CreateGatewayOrderRequest;
import com.none.erp.payment.application.dto.PaymentGatewayDto.GatewayOrderResponse;
import com.none.erp.payment.application.dto.PaymentGatewayDto.WebhookAcknowledgement;
import com.none.erp.payment.application.gateway.PaymentGateway;
import com.none.erp.payment.application.gateway.PaymentGateway.GatewayOrder;
import com.none.erp.payment.application.gateway.PaymentGateway.GatewayOrderRequest;
import com.none.erp.payment.application.gateway.PaymentGateway.GatewayRefund;
import com.none.erp.payment.application.gateway.PaymentGateway.GatewayRefundRequest;
import com.none.erp.payment.domain.enums.PaymentStatus;
import com.none.erp.payment.domain.model.Payment;
import com.none.erp.payment.domain.model.PaymentTransaction;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.domain.repository.PaymentTransactionRepository;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.payment.infrastructure.gateway.razorpay.RazorpayPaymentGateway;
import com.none.erp.payment.infrastructure.gateway.razorpay.RazorpayProperties;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Gateway-backed payment flows (EPIC-06 / F-06.4). Order creation, webhook
 * processing, and gateway refund initiation are supported when a
 * {@link PaymentGateway} bean is configured (Razorpay); without one the
 * service degrades to the previous record-only behaviour.
 *
 * <p>Gateway state is tracked exclusively through {@code payment_transactions}
 * log rows: the order id links a payment session to the gateway, and webhook
 * events append captured/failed/refund rows. Webhook handling is idempotent —
 * an event already recorded for the same provider transaction id and status is
 * skipped.</p>
 */
@Service
public class PaymentGatewayService {

    static final String PROVIDER_CODE = "RAZORPAY";
    static final String TXN_ORDER_CREATED = "ORDER_CREATED";
    static final String TXN_CAPTURED = "CAPTURED";
    static final String TXN_FAILED = "FAILED";
    static final String TXN_REFUND_INITIATED = "REFUND_INITIATED";
    static final String TXN_REFUND_PROCESSED = "REFUND_PROCESSED";

    private static final Logger log = LoggerFactory.getLogger(PaymentGatewayService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final RefundRepository refundRepository;
    private final ObjectProvider<PaymentGateway> gatewayProvider;
    private final RazorpayProperties razorpayProperties;
    private final ObjectMapper objectMapper;

    public PaymentGatewayService(
            PaymentRepository paymentRepository,
            PaymentTransactionRepository transactionRepository,
            RefundRepository refundRepository,
            ObjectProvider<PaymentGateway> gatewayProvider,
            RazorpayProperties razorpayProperties,
            ObjectMapper objectMapper
    ) {
        this.paymentRepository = paymentRepository;
        this.transactionRepository = transactionRepository;
        this.refundRepository = refundRepository;
        this.gatewayProvider = gatewayProvider;
        this.razorpayProperties = razorpayProperties;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public GatewayOrderResponse createGatewayOrder(
            Long paymentId,
            Long targetOrganizationId,
            CreateGatewayOrderRequest request
    ) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);
        PaymentGateway gateway = requireGateway();

        Payment payment = paymentRepository.findByIdAndOrganizationId(paymentId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Payment record not found with ID: " + paymentId));
        if (PaymentStatus.COMPLETED.name().equals(payment.getStatus())) {
            throw new IllegalArgumentException(
                    "Payment " + paymentId + " is already completed; refusing to create a gateway order");
        }

        long amountMinor = PaymentGateway.toMinorUnits(payment.getAmount());
        GatewayOrder order = gateway.createOrder(new GatewayOrderRequest(
                "payment:" + paymentId,
                amountMinor,
                payment.getCurrency(),
                paymentId,
                organizationId
        ));

        transactionRepository.save(new PaymentTransaction(
                null,
                paymentId,
                gateway.providerCode(),
                order.gatewayOrderId(),
                request == null ? null : request.requestId(),
                null,
                "Gateway order created",
                TXN_ORDER_CREATED,
                OffsetDateTime.now(),
                OffsetDateTime.now()
        ));

        return new GatewayOrderResponse(
                gateway.providerCode(),
                order.gatewayOrderId(),
                order.amountMinor(),
                order.currency(),
                razorpayProperties.keyId()
        );
    }

    /**
     * Receives a Razorpay webhook. The caller is unauthenticated; authenticity
     * is established by the {@code X-Razorpay-Signature} HMAC of the raw body.
     */
    @Transactional
    public WebhookAcknowledgement handleWebhook(String signature, String payload) {
        if (!RazorpayPaymentGateway.verifyWebhookSignature(payload, signature, razorpayProperties.webhookSecret())) {
            throw new IllegalArgumentException("Invalid payment gateway webhook signature");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Malformed payment gateway webhook payload");
        }

        String event = root.path("event").asText("");
        switch (event) {
            case "payment.captured" -> handlePaymentEvent(root, TXN_CAPTURED, PaymentStatus.COMPLETED.name());
            case "payment.failed" -> handlePaymentEvent(root, TXN_FAILED, PaymentStatus.FAILED.name());
            case "refund.processed" -> handleRefundProcessed(root);
            default -> log.debug("Ignoring unsupported payment gateway webhook event: {}", event);
        }
        return new WebhookAcknowledgement(true, event);
    }

    /**
     * Initiates a gateway refund for an approved ERP refund. Returns the
     * gateway refund id, or empty when no gateway is configured or the payment
     * has no captured gateway transaction (manual settlement applies).
     */
    @Transactional
    public Optional<String> initiateGatewayRefund(Long paymentId, BigDecimal amount, String refundNo, String reason) {
        PaymentGateway gateway = gatewayProvider.getIfAvailable();
        if (gateway == null) {
            log.info("Payment gateway not configured; refund {} remains manual", refundNo);
            return Optional.empty();
        }

        String capturedGatewayPaymentId = transactionRepository
                .findLatestByProviderAndPaymentIdAndStatus(PROVIDER_CODE, paymentId, TXN_CAPTURED)
                .map(PaymentTransaction::getProviderTransactionId)
                .orElse(null);
        if (capturedGatewayPaymentId == null || capturedGatewayPaymentId.isBlank()) {
            log.info("Payment {} has no captured gateway transaction; refund {} remains manual", paymentId, refundNo);
            return Optional.empty();
        }

        GatewayRefund refund = gateway.createRefund(new GatewayRefundRequest(
                capturedGatewayPaymentId,
                PaymentGateway.toMinorUnits(amount),
                reason
        ));

        transactionRepository.save(new PaymentTransaction(
                null,
                paymentId,
                gateway.providerCode(),
                refund.gatewayRefundId(),
                refundNo,
                null,
                "Gateway refund initiated",
                TXN_REFUND_INITIATED,
                OffsetDateTime.now(),
                OffsetDateTime.now()
        ));
        return Optional.of(refund.gatewayRefundId());
    }

    private void handlePaymentEvent(JsonNode root, String transactionStatus, String paymentStatus) {
        JsonNode paymentEntity = root.path("payload").path("payment").path("entity");
        String gatewayPaymentId = paymentEntity.path("id").asText(null);
        String gatewayOrderId = paymentEntity.path("order_id").asText(null);

        if (gatewayOrderId == null || gatewayOrderId.isBlank()) {
            log.warn("Payment gateway webhook {} carries no order_id; cannot correlate", transactionStatus);
            return;
        }
        if (transactionRepository.existsByProviderAndTransactionIdAndStatus(
                PROVIDER_CODE, gatewayPaymentId, transactionStatus)) {
            log.info("Duplicate payment gateway webhook for payment {} status {}; skipping",
                    gatewayPaymentId, transactionStatus);
            return;
        }

        Long paymentId = transactionRepository.findLatestByProviderAndTransactionId(PROVIDER_CODE, gatewayOrderId)
                .map(PaymentTransaction::getPaymentId)
                .orElse(null);
        if (paymentId == null) {
            log.warn("Payment gateway webhook {} references unknown order {}; ignoring",
                    transactionStatus, gatewayOrderId);
            return;
        }

        transactionRepository.save(new PaymentTransaction(
                null,
                paymentId,
                PROVIDER_CODE,
                gatewayPaymentId,
                null,
                null,
                "Webhook confirmation",
                transactionStatus,
                OffsetDateTime.now(),
                OffsetDateTime.now()
        ));
        paymentRepository.updateStatus(paymentId, paymentStatus);
        log.info("Payment {} marked {} via gateway webhook (gateway payment {})",
                paymentId, paymentStatus, gatewayPaymentId);
    }

    private void handleRefundProcessed(JsonNode root) {
        JsonNode refundEntity = root.path("payload").path("refund").path("entity");
        String gatewayRefundId = refundEntity.path("id").asText(null);
        String gatewayPaymentId = refundEntity.path("payment_id").asText(null);

        refundRepository.findByGatewayRefundId(gatewayRefundId).ifPresentOrElse(
                refund -> refundRepository.updateStatus(refund.getId(), "PROCESSED"),
                () -> log.warn("Gateway refund webhook for unknown refund id {}; ignoring", gatewayRefundId)
        );

        if (gatewayPaymentId == null || gatewayPaymentId.isBlank()) {
            return;
        }
        transactionRepository.findLatestByProviderAndTransactionId(PROVIDER_CODE, gatewayPaymentId)
                .map(PaymentTransaction::getPaymentId)
                .ifPresent(paymentId -> transactionRepository.save(new PaymentTransaction(
                        null,
                        paymentId,
                        PROVIDER_CODE,
                        gatewayRefundId,
                        null,
                        null,
                        "Webhook confirmation",
                        TXN_REFUND_PROCESSED,
                        OffsetDateTime.now(),
                        OffsetDateTime.now()
                )));
    }

    private PaymentGateway requireGateway() {
        PaymentGateway gateway = gatewayProvider.getIfAvailable();
        if (gateway == null) {
            throw new IllegalStateException(
                    "Payment gateway is not configured; set erp.payment.gateway.razorpay.enabled=true with credentials");
        }
        return gateway;
    }
}