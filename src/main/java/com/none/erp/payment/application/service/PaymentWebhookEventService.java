package com.none.erp.payment.application.service;

import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

/**
 * Webhook event audit writes commit independently of the surrounding webhook
 * transaction (REQUIRES_NEW), so evidence of received or malformed deliveries
 * survives even when the outer processing rolls back. Kept as a separate bean
 * because self-invocation would bypass the proxy and the propagation.
 */
@Service
public class PaymentWebhookEventService {
    private final PaymentGatewayOrderRepository orderRepository;

    public PaymentWebhookEventService(PaymentGatewayOrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean registerWebhookEvent(String provider, String eventId, String eventType,
                                        String payloadSha256, String status) {
        return orderRepository.registerWebhookEvent(provider, eventId, eventType, payloadSha256, status);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markWebhookProcessed(String provider, String eventId, String status, OffsetDateTime processedAt) {
        return orderRepository.markWebhookProcessed(provider, eventId, status, processedAt);
    }
}
