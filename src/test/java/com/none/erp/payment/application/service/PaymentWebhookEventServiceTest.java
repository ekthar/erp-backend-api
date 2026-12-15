package com.none.erp.payment.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository.GatewayOrder;
import com.none.erp.sale.domain.repository.SaleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V507 webhook idempotency regression tests. The gateway order repository deduplicates webhook
 * deliveries on (provider, event_id): the first insert wins, and a replay whose stored row is
 * already terminal (PROCESSED/IGNORED) must short-circuit to DUPLICATE without re-applying the
 * payment. A bad signature or malformed payload must be rejected before any state change.
 */
@ExtendWith(MockitoExtension.class)
class PaymentWebhookEventServiceTest {
    private static final String PROVIDER = "RAZORPAY";

    @Mock PaymentGatewayOrderRepository orders;
    @Mock SaleRepository sales;
    @Mock ObjectProvider<RazorpayGatewayPort> gatewayProvider;
    @Mock RazorpayGatewayPort gateway;

    private RazorpayPaymentService service() {
        return new RazorpayPaymentService(orders, sales, gatewayProvider,
                new ObjectMapper(), new PaymentWebhookEventService(orders));
    }

    private GatewayOrder order() {
        return new GatewayOrder(1L, 42L, 99L, PROVIDER, "order_1", "checkout-1",
                new BigDecimal("10.00"), "INR", "CREATED", null,
                OffsetDateTime.now(), OffsetDateTime.now(), null);
    }

    private static final String CAPTURED_BODY =
            "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_1\",\"order_id\":\"order_1\"}}}}";

    @Test
    void replayedWebhookEventIdDoesNotDoubleApplyThePayment() {
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(gateway.verifyWebhookSignature(anyString(), eq("sig"))).thenReturn(true);
        when(orders.findByProviderOrderId(PROVIDER, "order_1")).thenReturn(Optional.of(order()));
        // First delivery inserts the event row; the replay hits the same (provider, event_id).
        when(orders.registerWebhookEvent(eq(PROVIDER), eq("evt_1"), eq("payment.captured"), anyString(), eq("RECEIVED")))
                .thenReturn(true)
                .thenReturn(false);
        when(orders.findWebhookEventStatus(PROVIDER, "evt_1")).thenReturn(Optional.of("PROCESSED"));

        var first = service().handleWebhook(CAPTURED_BODY, "sig", "evt_1");
        var replay = service().handleWebhook(CAPTURED_BODY, "sig", "evt_1");

        assertThat(first.status()).isEqualTo("PROCESSED");
        assertThat(replay.status()).isEqualTo("DUPLICATE");
        // Exactly one application of the payment across both deliveries of the same event id.
        verify(orders, times(1)).markPaymentVerified(eq(42L), eq(PROVIDER), eq("order_1"), eq("pay_1"), any());
    }

    @Test
    void invalidWebhookSignatureIsRejectedBeforeAnyStateChange() {
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(gateway.verifyWebhookSignature(anyString(), eq("bad-sig"))).thenReturn(false);

        assertThatThrownBy(() -> service().handleWebhook(CAPTURED_BODY, "bad-sig", "evt_1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid Razorpay webhook signature");

        verify(orders, never()).registerWebhookEvent(anyString(), anyString(), anyString(), anyString(), anyString());
        verify(orders, never()).markPaymentVerified(anyLong(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void malformedSignedPayloadIsRejectedAndRecordedAsFailed() {
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(gateway.verifyWebhookSignature(anyString(), eq("sig"))).thenReturn(true);
        when(orders.registerWebhookEvent(eq(PROVIDER), eq("evt_bad"), eq("UNKNOWN"), anyString(), eq("RECEIVED")))
                .thenReturn(true);

        assertThatThrownBy(() -> service().handleWebhook("{\"event\":\"payment.captured\"", "sig", "evt_bad"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid Razorpay webhook payload");

        verify(orders).markWebhookProcessed(eq(PROVIDER), eq("evt_bad"), eq("FAILED"), any());
        verify(orders, never()).markPaymentVerified(anyLong(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void eventServiceDelegatesToTheRepositoryUnderItsOwnTransaction() {
        when(orders.registerWebhookEvent(PROVIDER, "evt_2", "order.paid", "sha", "RECEIVED")).thenReturn(true);
        when(orders.markWebhookProcessed(eq(PROVIDER), eq("evt_2"), eq("PROCESSED"), any())).thenReturn(true);

        var eventService = new PaymentWebhookEventService(orders);

        assertThat(eventService.registerWebhookEvent(PROVIDER, "evt_2", "order.paid", "sha", "RECEIVED")).isTrue();
        assertThat(eventService.markWebhookProcessed(PROVIDER, "evt_2", "PROCESSED", OffsetDateTime.now())).isTrue();
    }
}
