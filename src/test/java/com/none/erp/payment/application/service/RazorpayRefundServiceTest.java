package com.none.erp.payment.application.service;

import com.none.erp.payment.domain.model.Payment;
import com.none.erp.payment.domain.model.PaymentMethod;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository;
import com.none.erp.payment.domain.repository.PaymentMethodRepository;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.domain.repository.PaymentTransactionRepository;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.payment.application.service.RazorpayRefundFinalizer;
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

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RazorpayRefundServiceTest {
    @Mock RefundRepository refunds;
    @Mock PaymentRepository payments;
    @Mock PaymentMethodRepository methods;
    @Mock PaymentGatewayOrderRepository orders;
    @Mock PaymentTransactionRepository transactions;
    @Mock ObjectProvider<RazorpayGatewayPort> gatewayProvider;
    @Mock RazorpayGatewayPort gateway;

    private RazorpayRefundService serviceWith(RazorpayRefundFinalizer finalizer) {
        return new RazorpayRefundService(refunds, payments, methods, orders, finalizer, gatewayProvider);
    }

    @AfterEach
    void clear() { CurrentUserContext.clear(); }

    @Test
    void processesOnlyApprovedTenantOwnedRazorpayRefunds() {
        CurrentUserContext.set(7L, 42L);
        Refund refund = mock(Refund.class);
        Payment payment = mock(Payment.class);
        PaymentMethod method = mock(PaymentMethod.class);
        when(refunds.findByIdAndOrganizationId(5L, 42L)).thenReturn(Optional.of(refund));
        when(refund.getStatus()).thenReturn("APPROVED");
        when(refund.getPaymentId()).thenReturn(11L);
        when(refund.getSaleId()).thenReturn(90L);
        when(refund.getId()).thenReturn(5L);
        when(refund.getOrganizationId()).thenReturn(42L);
        when(refund.getAmount()).thenReturn(new BigDecimal("20.00"));
        when(refund.getRefundNo()).thenReturn("RF-5");
        when(refund.getReason()).thenReturn("customer request");
        when(payments.findByIdAndOrganizationId(11L, 42L)).thenReturn(Optional.of(payment));
        when(payment.getPaymentMethodId()).thenReturn(3L);
        when(payment.getReferenceNo()).thenReturn("pay_1");
        when(methods.findById(3L, 42L)).thenReturn(Optional.of(method));
        when(method.getMethodType()).thenReturn("RAZORPAY");
        when(orders.findLatestBySaleId(42L, "RAZORPAY", 90L)).thenReturn(Optional.of(
                new PaymentGatewayOrderRepository.GatewayOrder(1L, 42L, 90L, "RAZORPAY", "order_1", "k-1",
                        new BigDecimal("20.00"), "INR", "VERIFIED", "pay_1", OffsetDateTime.now(), OffsetDateTime.now(), OffsetDateTime.now())));
        when(refunds.claimApprovedForProcessing(5L, 42L)).thenReturn(true);
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(gateway.createRefund("pay_1", new BigDecimal("20.00"), "RF-5"))
                .thenReturn(new RazorpayGatewayPort.RefundResult("rfp_1", "pay_1", new BigDecimal("20.00"), "processed"));

        serviceWith(new RazorpayRefundFinalizer(refunds, transactions))
                .processApprovedRefund(5L);

        verify(refunds).claimApprovedForProcessing(5L, 42L);
        verify(refunds).update(eq(5L), argThat(value -> "PROCESSED".equalsIgnoreCase(value.getStatus())));
        verify(transactions).save(argThat(value -> "RAZORPAY".equals(value.getProvider())
                && "rfp_1".equals(value.getProviderTransactionId())));
    }

    @Test
    void neverCallsProviderWhenAnotherRequestAlreadyClaimedTheRefund() {
        CurrentUserContext.set(7L, 42L);
        Refund refund = mock(Refund.class);
        Payment payment = mock(Payment.class);
        PaymentMethod method = mock(PaymentMethod.class);
        when(refunds.findByIdAndOrganizationId(5L, 42L)).thenReturn(Optional.of(refund));
        when(refund.getStatus()).thenReturn("APPROVED");
        when(refund.getPaymentId()).thenReturn(11L);
        when(refund.getSaleId()).thenReturn(90L);
        when(payments.findByIdAndOrganizationId(11L, 42L)).thenReturn(Optional.of(payment));
        when(payment.getPaymentMethodId()).thenReturn(3L);
        when(payment.getReferenceNo()).thenReturn("pay_1");
        when(methods.findById(3L, 42L)).thenReturn(Optional.of(method));
        when(method.getMethodType()).thenReturn("RAZORPAY");
        when(orders.findLatestBySaleId(42L, "RAZORPAY", 90L)).thenReturn(Optional.of(
                new PaymentGatewayOrderRepository.GatewayOrder(1L, 42L, 90L, "RAZORPAY", "order_1", "k-1",
                        new BigDecimal("20.00"), "INR", "VERIFIED", "pay_1", OffsetDateTime.now(), OffsetDateTime.now(), OffsetDateTime.now())));
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(refunds.claimApprovedForProcessing(5L, 42L)).thenReturn(false);

        assertThatThrownBy(() -> serviceWith(new RazorpayRefundFinalizer(refunds, transactions))
                .processApprovedRefund(5L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("concurrently claimed");

        verify(gateway, never()).createRefund(any(), any(), any());
        verifyNoInteractions(transactions);
        verify(refunds, never()).update(anyLong(), any());
    }

    @Test
    void marksRefundFailedWhenProviderRejectsAfterClaim() {
        CurrentUserContext.set(7L, 42L);
        Refund refund = mock(Refund.class);
        Payment payment = mock(Payment.class);
        PaymentMethod method = mock(PaymentMethod.class);
        when(refunds.findByIdAndOrganizationId(5L, 42L)).thenReturn(Optional.of(refund));
        when(refund.getStatus()).thenReturn("APPROVED");
        when(refund.getPaymentId()).thenReturn(11L);
        when(refund.getSaleId()).thenReturn(90L);
        when(refund.getId()).thenReturn(5L);
        when(refund.getOrganizationId()).thenReturn(42L);
        when(refund.getAmount()).thenReturn(new BigDecimal("20.00"));
        when(refund.getRefundNo()).thenReturn("RF-5");
        when(payments.findByIdAndOrganizationId(11L, 42L)).thenReturn(Optional.of(payment));
        when(payment.getPaymentMethodId()).thenReturn(3L);
        when(payment.getReferenceNo()).thenReturn("pay_1");
        when(methods.findById(3L, 42L)).thenReturn(Optional.of(method));
        when(method.getMethodType()).thenReturn("RAZORPAY");
        when(orders.findLatestBySaleId(42L, "RAZORPAY", 90L)).thenReturn(Optional.of(
                new PaymentGatewayOrderRepository.GatewayOrder(1L, 42L, 90L, "RAZORPAY", "order_1", "k-1",
                        new BigDecimal("20.00"), "INR", "VERIFIED", "pay_1", OffsetDateTime.now(), OffsetDateTime.now(), OffsetDateTime.now())));
        when(refunds.claimApprovedForProcessing(5L, 42L)).thenReturn(true);
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        // Definitive provider rejection (4xx-style validation failure before any money moved)
        when(gateway.createRefund(any(), any(), any()))
                .thenThrow(new IllegalArgumentException("refund amount exceeds the maximum refundable amount"));

        assertThatThrownBy(() -> serviceWith(new RazorpayRefundFinalizer(refunds, transactions))
                .processApprovedRefund(5L))
                .isInstanceOf(IllegalArgumentException.class);

        verify(refunds).update(eq(5L), argThat(value ->
                "FAILED".equalsIgnoreCase(value.getStatus())
                        && value.getReason() != null
                        && value.getReason().contains("Refund rejected by Razorpay")));
        verifyNoInteractions(transactions);
    }

    @Test
    void marksRefundProcessingWhenGatewayOutcomeIsUncertain() {
        CurrentUserContext.set(7L, 42L);
        Refund refund = mock(Refund.class);
        Payment payment = mock(Payment.class);
        PaymentMethod method = mock(PaymentMethod.class);
        when(refunds.findByIdAndOrganizationId(5L, 42L)).thenReturn(Optional.of(refund));
        when(refund.getStatus()).thenReturn("APPROVED");
        when(refund.getPaymentId()).thenReturn(11L);
        when(refund.getSaleId()).thenReturn(90L);
        when(refund.getId()).thenReturn(5L);
        when(refund.getOrganizationId()).thenReturn(42L);
        when(refund.getAmount()).thenReturn(new BigDecimal("20.00"));
        when(refund.getRefundNo()).thenReturn("RF-5");
        when(payments.findByIdAndOrganizationId(11L, 42L)).thenReturn(Optional.of(payment));
        when(payment.getPaymentMethodId()).thenReturn(3L);
        when(payment.getReferenceNo()).thenReturn("pay_1");
        when(methods.findById(3L, 42L)).thenReturn(Optional.of(method));
        when(method.getMethodType()).thenReturn("RAZORPAY");
        when(orders.findLatestBySaleId(42L, "RAZORPAY", 90L)).thenReturn(Optional.of(
                new PaymentGatewayOrderRepository.GatewayOrder(1L, 42L, 90L, "RAZORPAY", "order_1", "k-1",
                        new BigDecimal("20.00"), "INR", "VERIFIED", "pay_1", OffsetDateTime.now(), OffsetDateTime.now(), OffsetDateTime.now())));
        when(refunds.claimApprovedForProcessing(5L, 42L)).thenReturn(true);
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        // Uncertain outcome (timeout / network failure): the refund may exist at the provider.
        when(gateway.createRefund(any(), any(), any())).thenThrow(new IllegalStateException("Read timed out"));

        assertThatThrownBy(() -> serviceWith(new RazorpayRefundFinalizer(refunds, transactions))
                .processApprovedRefund(5L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Read timed out");

        verify(refunds).update(eq(5L), argThat(value ->
                "PROCESSING".equalsIgnoreCase(value.getStatus())
                        && value.getReason() != null
                        && value.getReason().contains("outcome uncertain")));
        verifyNoInteractions(transactions);
    }

    @Test
    void rejectsNonApprovedRefundBeforeCallingProvider() {
        CurrentUserContext.set(7L, 42L);
        Refund refund = mock(Refund.class);
        when(refunds.findByIdAndOrganizationId(5L, 42L)).thenReturn(Optional.of(refund));
        when(refund.getStatus()).thenReturn("PENDING_AUTHORIZATION");

        assertThatThrownBy(() -> serviceWith(new RazorpayRefundFinalizer(refunds, transactions))
                .processApprovedRefund(5L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("approved");
        verifyNoInteractions(gatewayProvider, payments, methods, orders, transactions);
    }
}
