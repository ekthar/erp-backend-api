package com.none.erp.payment.infrastructure.persistence.jooq;

import com.none.erp.payment.domain.enums.GatewayOrderStatus;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPaymentGatewayOrderRepository implements PaymentGatewayOrderRepository {
    private static final Table<Record> ORDERS = table("payment_gateway_orders");
    private static final Table<Record> EVENTS = table("payment_gateway_webhook_events");
    private final DSLContext dsl;

    public JooqPaymentGatewayOrderRepository(DSLContext dsl) { this.dsl = dsl; }

    @Override
    public void lockIdempotencyKey(Long organizationId, String provider, String idempotencyKey) {
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtext(?))",
                organizationId + ":gateway-order:" + provider + ":" + idempotencyKey);
    }

    @Override
    public Optional<GatewayOrder> findByOrganizationIdAndIdempotencyKey(Long organizationId, String provider, String idempotencyKey) {
        return dsl.selectFrom(ORDERS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("provider", String.class).eq(provider))
                .and(field("idempotency_key", String.class).eq(idempotencyKey))
                .fetchOptional(this::mapOrder);
    }

    @Override
    public Optional<GatewayOrder> findByProviderOrderId(Long organizationId, String provider, String providerOrderId) {
        return dsl.selectFrom(ORDERS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("provider", String.class).eq(provider))
                .and(field("provider_order_id", String.class).eq(providerOrderId))
                .fetchOptional(this::mapOrder);
    }

    @Override
    public Optional<GatewayOrder> findByProviderOrderId(String provider, String providerOrderId) {
        return dsl.selectFrom(ORDERS)
                .where(field("provider", String.class).eq(provider))
                .and(field("provider_order_id", String.class).eq(providerOrderId))
                .fetchOptional(this::mapOrder);
    }

    @Override
    public Optional<GatewayOrder> findLatestBySaleId(Long organizationId, String provider, Long saleId) {
        return dsl.selectFrom(ORDERS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("provider", String.class).eq(provider))
                .and(field("sale_id", Long.class).eq(saleId))
                .orderBy(field("created_at").desc())
                .limit(1)
                .fetchOptional(this::mapOrder);
    }

    @Override
    public GatewayOrder save(GatewayOrder order) {
        Record record = dsl.insertInto(ORDERS)
                .set(field("organization_id", Long.class), order.organizationId())
                .set(field("sale_id", Long.class), order.saleId())
                .set(field("provider", String.class), order.provider())
                .set(field("provider_order_id", String.class), order.providerOrderId())
                .set(field("idempotency_key", String.class), order.idempotencyKey())
                .set(field("amount", BigDecimal.class), order.amount())
                .set(field("currency", String.class), order.currency())
                .set(field("status", String.class), order.status())
                .set(field("provider_payment_id", String.class), order.providerPaymentId())
                .set(field("created_at", OffsetDateTime.class), order.createdAt())
                .set(field("updated_at", OffsetDateTime.class), order.updatedAt())
                .set(field("verified_at", OffsetDateTime.class), order.verifiedAt())
                // returning() on a plain table renders no RETURNING clause (empty
                // table.fields()); return the id and reload the row.
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) throw new IllegalStateException("Payment gateway order was not persisted");
        return findById(order.organizationId(), record.get(field("id", Long.class)))
                .orElseThrow(() -> new IllegalStateException("Payment gateway order was not reloaded after insert"));
    }

    @Override
    public boolean markPaymentVerified(Long organizationId, String provider, String providerOrderId,
                                       String providerPaymentId, OffsetDateTime verifiedAt) {
        return dsl.update(ORDERS)
                .set(field("provider_payment_id", String.class), providerPaymentId)
                .set(field("status", String.class), GatewayOrderStatus.VERIFIED.name())
                .set(field("verified_at", OffsetDateTime.class), verifiedAt)
                .set(field("updated_at", OffsetDateTime.class), verifiedAt)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("provider", String.class).eq(provider))
                .and(field("provider_order_id", String.class).eq(providerOrderId))
                .execute() == 1;
    }

    @Override
    public boolean updateStatus(Long organizationId, String provider, String providerOrderId,
                                String status, OffsetDateTime updatedAt) {
        return dsl.update(ORDERS)
                .set(field("status", String.class), status)
                .set(field("updated_at", OffsetDateTime.class), updatedAt)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("provider", String.class).eq(provider))
                .and(field("provider_order_id", String.class).eq(providerOrderId))
                .execute() == 1;
    }

    @Override
    public boolean registerWebhookEvent(String provider, String eventId, String eventType,
                                        String payloadSha256, String status) {
        return dsl.insertInto(EVENTS)
                .set(field("provider", String.class), provider)
                .set(field("event_id", String.class), eventId)
                .set(field("event_type", String.class), eventType)
                .set(field("payload_sha256", String.class), payloadSha256)
                .set(field("status", String.class), status)
                .onConflict(field("provider", String.class), field("event_id", String.class))
                .doNothing()
                .execute() == 1;
    }

    @Override
    public boolean markWebhookProcessed(String provider, String eventId, String status, OffsetDateTime processedAt) {
        return dsl.update(EVENTS)
                .set(field("status", String.class), status)
                .set(field("processed_at", OffsetDateTime.class), processedAt)
                .where(field("provider", String.class).eq(provider))
                .and(field("event_id", String.class).eq(eventId))
                .execute() == 1;
    }

    @Override
    public Optional<String> findWebhookEventStatus(String provider, String eventId) {
        return dsl.select(field("status", String.class))
                .from(EVENTS)
                .where(field("provider", String.class).eq(provider))
                .and(field("event_id", String.class).eq(eventId))
                .fetchOptional(0, String.class);
    }

    private Optional<GatewayOrder> findById(Long organizationId, Long id) {
        return dsl.select().from(ORDERS)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(this::mapOrder);
    }

    private GatewayOrder mapOrder(Record record) {
        return new GatewayOrder(
                record.get(field("id"), Long.class),
                record.get(field("organization_id"), Long.class),
                record.get(field("sale_id"), Long.class),
                record.get(field("provider"), String.class),
                record.get(field("provider_order_id"), String.class),
                record.get(field("idempotency_key"), String.class),
                record.get(field("amount"), BigDecimal.class),
                record.get(field("currency"), String.class),
                record.get(field("status"), String.class),
                record.get(field("provider_payment_id"), String.class),
                record.get(field("created_at"), OffsetDateTime.class),
                record.get(field("updated_at"), OffsetDateTime.class),
                record.get(field("verified_at"), OffsetDateTime.class));
    }
}
