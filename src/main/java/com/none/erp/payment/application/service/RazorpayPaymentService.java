package com.none.erp.payment.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.payment.application.dto.RazorpayPaymentDto;
import com.none.erp.payment.domain.enums.GatewayOrderStatus;
import com.none.erp.payment.domain.enums.WebhookEventStatus;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository.GatewayOrder;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleStatus;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.HexFormat;

@Service
public class RazorpayPaymentService {
    private static final Logger log = LoggerFactory.getLogger(RazorpayPaymentService.class);
    private static final String PROVIDER = "RAZORPAY";
    private final PaymentGatewayOrderRepository orderRepository;
    private final SaleRepository saleRepository;
    private final ObjectProvider<RazorpayGatewayPort> gatewayProvider;
    private final ObjectMapper objectMapper;
    private final PaymentWebhookEventService webhookEventService;

    public RazorpayPaymentService(PaymentGatewayOrderRepository orderRepository,
                                  SaleRepository saleRepository,
                                  ObjectProvider<RazorpayGatewayPort> gatewayProvider,
                                  ObjectMapper objectMapper,
                                  PaymentWebhookEventService webhookEventService) {
        this.orderRepository = orderRepository;
        this.saleRepository = saleRepository;
        this.gatewayProvider = gatewayProvider;
        this.objectMapper = objectMapper;
        this.webhookEventService = webhookEventService;
    }

    @Transactional
    public RazorpayPaymentDto.OrderResponse createOrder(RazorpayPaymentDto.CreateOrderRequest request) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(() -> new IllegalArgumentException("Organization context is required"));
        Sale sale = saleRepository.findById(request.saleId(), organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Sale not found with ID: " + request.saleId()));
        if (!SaleStatus.fromCode(sale.getStatus()).acceptsPaymentInitiation()) {
            throw new IllegalStateException("A Razorpay order can only be created for an unpaid sale");
        }
        orderRepository.lockIdempotencyKey(organizationId, PROVIDER, request.idempotencyKey());
        var existing = orderRepository.findByOrganizationIdAndIdempotencyKey(
                organizationId, PROVIDER, request.idempotencyKey());
        if (existing.isPresent()) {
            GatewayOrder prior = existing.get();
            if (!prior.saleId().equals(request.saleId())) {
                throw new IllegalArgumentException("Idempotency key is already used for another sale");
            }
            return map(prior);
        }
        RazorpayGatewayPort gateway = gatewayProvider.getIfAvailable();
        if (gateway == null) {
            throw new IllegalStateException("Razorpay payment gateway is not enabled");
        }
        String receipt = "sale-" + sale.getId();
        RazorpayGatewayPort.OrderResult created = gateway.createOrder(
                sale.getGrandTotal(), sale.getCurrency(), receipt, request.idempotencyKey());
        OffsetDateTime now = OffsetDateTime.now();
        return map(orderRepository.save(new GatewayOrder(
                null, organizationId, sale.getId(), PROVIDER, created.orderId(),
                request.idempotencyKey(), created.amount(), created.currency(),
                GatewayOrderStatus.CREATED.name(), null, now, now, null)));
    }

    @Transactional
    public RazorpayPaymentDto.OrderResponse verifyPayment(RazorpayPaymentDto.VerifyPaymentRequest request) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(() -> new IllegalArgumentException("Organization context is required"));
        GatewayOrder order = orderRepository.findByProviderOrderId(organizationId, PROVIDER, request.providerOrderId())
                .orElseThrow(() -> new IllegalArgumentException("Razorpay order not found"));
        if (order.providerPaymentId() != null && !order.providerPaymentId().equals(request.providerPaymentId())) {
            throw new IllegalArgumentException("A different payment is already associated with this order");
        }
        RazorpayGatewayPort gateway = gatewayProvider.getIfAvailable();
        if (gateway == null || !gateway.verifyPaymentSignature(
                request.providerOrderId(), request.providerPaymentId(), request.signature())) {
            throw new IllegalArgumentException("Invalid Razorpay payment signature");
        }
        if (!orderRepository.markPaymentVerified(organizationId, PROVIDER,
                request.providerOrderId(), request.providerPaymentId(), OffsetDateTime.now())) {
            throw new IllegalStateException("Razorpay payment verification could not be persisted");
        }
        return map(orderRepository.findByProviderOrderId(organizationId, PROVIDER, request.providerOrderId())
                .orElseThrow(() -> new IllegalStateException("Verified Razorpay order could not be reloaded")));
    }

    @Transactional
    public RazorpayPaymentDto.WebhookResponse handleWebhook(String rawBody, String signature, String eventId) {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("Razorpay webhook event ID is required");
        }
        RazorpayGatewayPort gateway = gatewayProvider.getIfAvailable();
        if (gateway == null || !gateway.verifyWebhookSignature(rawBody, signature)) {
            throw new IllegalArgumentException("Invalid Razorpay webhook signature");
        }
        String eventType = "UNKNOWN";
        try {
            JsonNode root = objectMapper.readTree(rawBody);
            eventType = root.path("event").asText("UNKNOWN");
            if (!webhookEventService.registerWebhookEvent(PROVIDER, eventId, eventType,
                    sha256(rawBody), WebhookEventStatus.RECEIVED.name())) {
                // Terminal rows are genuine duplicates. RECEIVED/FAILED rows mean a
                // previous delivery was accepted but never completed processing;
                // Razorpay retries those, so reprocess instead of stranding them.
                String existingStatus = orderRepository.findWebhookEventStatus(PROVIDER, eventId)
                        .orElse(WebhookEventStatus.PROCESSED.name());
                if (!WebhookEventStatus.RECEIVED.name().equals(existingStatus) && !WebhookEventStatus.FAILED.name().equals(existingStatus)) {
                    return new RazorpayPaymentDto.WebhookResponse(eventId, eventType, "DUPLICATE");
                }
            }
            String orderId = extractOrderId(root);
            String paymentId = extractPaymentId(root);
            boolean matched = false;
            if (orderId != null) {
                GatewayOrder order = orderRepository.findByProviderOrderId(PROVIDER, orderId).orElse(null);
                if (order != null) {
                    matched = true;
                    if ("payment.captured".equals(eventType) || "order.paid".equals(eventType)) {
                        if (isProviderPaymentConflict(order, paymentId)) {
                            // Same guard verifyPayment enforces: never overwrite the payment id
                            // already associated with the order from a webhook delivery.
                            log.warn("Razorpay webhook {} for order {} attempted to replace provider "
                                            + "payment id {} with {} — skipping verification",
                                    eventId, orderId, order.providerPaymentId(), paymentId);
                        } else {
                            orderRepository.markPaymentVerified(order.organizationId(), PROVIDER, orderId,
                                    paymentId, OffsetDateTime.now());
                        }
                    } else if ("payment.failed".equals(eventType)) {
                        orderRepository.updateStatus(order.organizationId(), PROVIDER, orderId,
                                GatewayOrderStatus.FAILED.name(), OffsetDateTime.now());
                    }
                }
            }
            webhookEventService.markWebhookProcessed(PROVIDER, eventId, matched ? WebhookEventStatus.PROCESSED.name() : WebhookEventStatus.IGNORED.name(), OffsetDateTime.now());
            return new RazorpayPaymentDto.WebhookResponse(eventId, eventType, matched ? WebhookEventStatus.PROCESSED.name() : WebhookEventStatus.IGNORED.name());
        } catch (Exception exception) {
            // Parsing can fail before the normal RECEIVED insert. Preserve a signed
            // malformed delivery as an auditable FAILED event instead of losing it.
            if ("UNKNOWN".equals(eventType)) {
                webhookEventService.registerWebhookEvent(PROVIDER, eventId, eventType,
                        sha256(rawBody), WebhookEventStatus.RECEIVED.name());
            }
            webhookEventService.markWebhookProcessed(PROVIDER, eventId, WebhookEventStatus.FAILED.name(), OffsetDateTime.now());
            throw new IllegalArgumentException("Invalid Razorpay webhook payload", exception);
        }
    }

    private boolean isProviderPaymentConflict(GatewayOrder order, String paymentId) {
        return order.providerPaymentId() != null
                && paymentId != null
                && !order.providerPaymentId().equals(paymentId);
    }

    private String extractOrderId(JsonNode root) {
        JsonNode payment = root.path("payload").path("payment").path("entity");
        String paymentOrderId = payment.path("order_id").asText(null);
        if (paymentOrderId != null) return paymentOrderId;
        return root.path("payload").path("order").path("entity").path("id").asText(null);
    }

    private String extractPaymentId(JsonNode root) {
        return root.path("payload").path("payment").path("entity").path("id").asText(null);
    }

    private String sha256(String body) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to hash webhook payload", exception);
        }
    }

    private RazorpayPaymentDto.OrderResponse map(GatewayOrder order) {
        return new RazorpayPaymentDto.OrderResponse(order.id(), order.saleId(), order.provider(),
                order.providerOrderId(), order.idempotencyKey(), order.amount(), order.currency(),
                order.status(), order.providerPaymentId(), order.createdAt(), order.verifiedAt());
    }
}
