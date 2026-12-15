package com.none.erp.payment.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.payment.application.dto.RazorpayPaymentDto;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository.GatewayOrder;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RazorpayPaymentServiceTest {
    @Mock PaymentGatewayOrderRepository orders;
    @Mock SaleRepository sales;
    @Mock ObjectProvider<RazorpayGatewayPort> gatewayProvider;
    @Mock RazorpayGatewayPort gateway;

    @AfterEach
    void clearContext() { CurrentUserContext.clear(); }

    @Test
    void createsOrderFromTenantScopedAuthoritativeSaleTotal() {
        CurrentUserContext.set(7L, 42L);
        Sale sale = mock(Sale.class);
        when(sale.getId()).thenReturn(99L);
        when(sale.getStatus()).thenReturn("DRAFT");
        when(sale.getGrandTotal()).thenReturn(new BigDecimal("125.50"));
        when(sale.getCurrency()).thenReturn("INR");
        when(sales.findById(99L, 42L)).thenReturn(Optional.of(sale));
        when(orders.findByOrganizationIdAndIdempotencyKey(42L, "RAZORPAY", "checkout-1"))
                .thenReturn(Optional.empty());
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(gateway.createOrder(new BigDecimal("125.50"), "INR", "sale-99", "checkout-1"))
                .thenReturn(new RazorpayGatewayPort.OrderResult("order_1", new BigDecimal("125.50"), "INR", "created"));
        when(orders.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var response = new RazorpayPaymentService(orders, sales, gatewayProvider, new ObjectMapper(), new PaymentWebhookEventService(orders))
                .createOrder(new RazorpayPaymentDto.CreateOrderRequest(99L, "checkout-1"));

        assertThat(response.providerOrderId()).isEqualTo("order_1");
        assertThat(response.amount()).isEqualByComparingTo("125.50");
        verify(sales).findById(99L, 42L);
        verify(orders).lockIdempotencyKey(42L, "RAZORPAY", "checkout-1");
    }

    @Test
    void rejectsReuseOfIdempotencyKeyForAnotherSale() {
        CurrentUserContext.set(7L, 42L);
        Sale sale = mock(Sale.class);
        when(sale.getStatus()).thenReturn("DRAFT");
        when(sales.findById(99L, 42L)).thenReturn(Optional.of(sale));
        when(orders.findByOrganizationIdAndIdempotencyKey(42L, "RAZORPAY", "checkout-1"))
                .thenReturn(Optional.of(new GatewayOrder(1L, 42L, 88L, "RAZORPAY", "order_1", "checkout-1",
                        new BigDecimal("10.00"), "INR", "CREATED", null, OffsetDateTime.now(), OffsetDateTime.now(), null)));

        assertThatThrownBy(() -> new RazorpayPaymentService(orders, sales, gatewayProvider, new ObjectMapper(), new PaymentWebhookEventService(orders))
                .createOrder(new RazorpayPaymentDto.CreateOrderRequest(99L, "checkout-1")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("another sale");
        verifyNoInteractions(gatewayProvider);
    }

    @Test
    void rejectsInvalidCheckoutSignature() {
        CurrentUserContext.set(7L, 42L);
        when(orders.findByProviderOrderId(42L, "RAZORPAY", "order_1"))
                .thenReturn(Optional.of(new GatewayOrder(1L, 42L, 99L, "RAZORPAY", "order_1", "checkout-1",
                        new BigDecimal("10.00"), "INR", "CREATED", null, OffsetDateTime.now(), OffsetDateTime.now(), null)));
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(gateway.verifyPaymentSignature("order_1", "pay_1", "bad")).thenReturn(false);

        assertThatThrownBy(() -> new RazorpayPaymentService(orders, sales, gatewayProvider, new ObjectMapper(), new PaymentWebhookEventService(orders))
                .verifyPayment(new RazorpayPaymentDto.VerifyPaymentRequest("order_1", "pay_1", "bad")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid Razorpay payment signature");
        verify(orders, never()).markPaymentVerified(anyLong(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void ignoresDuplicateSignedWebhook() {
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(gateway.verifyWebhookSignature(anyString(), eq("sig"))).thenReturn(true);
        when(orders.registerWebhookEvent(eq("RAZORPAY"), eq("evt_1"), eq("order.paid"), anyString(), eq("RECEIVED")))
                .thenReturn(false);
        when(orders.findWebhookEventStatus("RAZORPAY", "evt_1")).thenReturn(Optional.of("PROCESSED"));

        var response = new RazorpayPaymentService(orders, sales, gatewayProvider, new ObjectMapper(), new PaymentWebhookEventService(orders))
                .handleWebhook("{\"event\":\"order.paid\"}", "sig", "evt_1");

        assertThat(response.status()).isEqualTo("DUPLICATE");
        verify(orders, never()).markPaymentVerified(anyLong(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void marksMalformedSignedWebhookAsFailedForRetry() {
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(gateway.verifyWebhookSignature(anyString(), eq("sig"))).thenReturn(true);
        when(orders.registerWebhookEvent(eq("RAZORPAY"), eq("evt_bad"), eq("UNKNOWN"), anyString(), eq("RECEIVED")))
                .thenReturn(true);

        assertThatThrownBy(() -> new RazorpayPaymentService(orders, sales, gatewayProvider, new ObjectMapper(), new PaymentWebhookEventService(orders))
                .handleWebhook("{\"event\":\"order.paid\"", "sig", "evt_bad"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid Razorpay webhook payload");

        verify(orders).markWebhookProcessed(eq("RAZORPAY"), eq("evt_bad"), eq("FAILED"), any());
    }

    @Test
    void reprocessesWebhookWhoseEarlierDeliveryFailedMidProcessing() {
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(gateway.verifyWebhookSignature(anyString(), eq("sig"))).thenReturn(true);
        when(orders.registerWebhookEvent(eq("RAZORPAY"), eq("evt_2"), eq("payment.captured"), anyString(), eq("RECEIVED")))
                .thenReturn(false);
        when(orders.findWebhookEventStatus("RAZORPAY", "evt_2")).thenReturn(Optional.of("RECEIVED"));
        when(orders.findByProviderOrderId("RAZORPAY", "order_9")).thenReturn(Optional.of(
                new GatewayOrder(7L, 42L, 99L, "RAZORPAY", "order_9", "checkout-1",
                        new BigDecimal("10.00"), "INR", "CREATED", null,
                        OffsetDateTime.now(), OffsetDateTime.now(), null)));

        var response = new RazorpayPaymentService(orders, sales, gatewayProvider, new ObjectMapper(), new PaymentWebhookEventService(orders)).handleWebhook(
                "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_9\",\"order_id\":\"order_9\"}}}}",
                "sig", "evt_2");

        assertThat(response.status()).isEqualTo("PROCESSED");
        verify(orders).markPaymentVerified(eq(42L), eq("RAZORPAY"), eq("order_9"), eq("pay_9"), any());
    }
}
