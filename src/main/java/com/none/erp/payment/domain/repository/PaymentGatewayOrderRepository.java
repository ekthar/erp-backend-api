package com.none.erp.payment.domain.repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

public interface PaymentGatewayOrderRepository {
    void lockIdempotencyKey(Long organizationId, String provider, String idempotencyKey);
    Optional<GatewayOrder> findByOrganizationIdAndIdempotencyKey(Long organizationId, String provider, String idempotencyKey);
    Optional<GatewayOrder> findByProviderOrderId(Long organizationId, String provider, String providerOrderId);
    Optional<GatewayOrder> findByProviderOrderId(String provider, String providerOrderId);
    Optional<GatewayOrder> findLatestBySaleId(Long organizationId, String provider, Long saleId);
    GatewayOrder save(GatewayOrder order);
    boolean markPaymentVerified(Long organizationId, String provider, String providerOrderId,
                                String providerPaymentId, OffsetDateTime verifiedAt);
    boolean updateStatus(Long organizationId, String provider, String providerOrderId,
                         String status, OffsetDateTime updatedAt);
    boolean registerWebhookEvent(String provider, String eventId, String eventType,
                                 String payloadSha256, String status);
    boolean markWebhookProcessed(String provider, String eventId, String status, OffsetDateTime processedAt);
    Optional<String> findWebhookEventStatus(String provider, String eventId);

    record GatewayOrder(Long id, Long organizationId, Long saleId, String provider,
                        String providerOrderId, String idempotencyKey, BigDecimal amount,
                        String currency, String status, String providerPaymentId,
                        OffsetDateTime createdAt, OffsetDateTime updatedAt, OffsetDateTime verifiedAt) {}
}
