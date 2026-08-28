package com.none.erp.payment.application.service;

import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.payment.application.dto.PaymentDto;
import com.none.erp.payment.domain.model.Payment;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.event.PaymentCapturedEvent;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {
    @Mock PaymentRepository payments;
    @Mock OutboxEventAppender outboxEventAppender;

    private PaymentService service() {
        return new PaymentService(payments, outboxEventAppender);
    }

    @AfterEach
    void clear() { CurrentUserContext.clear(); }

    @Test
    void readsOnlyFromCurrentOrganization() {
        CurrentUserContext.set(7L, 42L);
        Payment payment = new Payment(11L, 42L, 90L, 3L, new BigDecimal("25.00"),
                "INR", "pay_1", "auth_1", "COMPLETED", OffsetDateTime.now(), 7L, OffsetDateTime.now());
        when(payments.findByIdAndOrganizationId(11L, 42L)).thenReturn(Optional.of(payment));

        var response = service().getPaymentById(11L);

        assertThat(response.organizationId()).isEqualTo(42L);
        assertThat(response.amount()).isEqualByComparingTo("25.00");
        verify(payments).findByIdAndOrganizationId(11L, 42L);
        verify(payments, never()).findById(11L);
    }

    @Test
    void deniesPaymentFromAnotherOrganization() {
        CurrentUserContext.set(7L, 42L);
        when(payments.findByIdAndOrganizationId(11L, 42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().getPaymentById(11L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");
    }

    @Test
    void regularUserCannotOverrideWriteOrganization() {
        CurrentUserContext.set(7L, 42L);
        var request = new PaymentDto.CreatePaymentRequest(90L, 3L, new BigDecimal("25.00"),
                "INR", "pay_1", "auth_1", "COMPLETED", OffsetDateTime.now(), 7L);
        when(payments.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service().createPayment(99L, request);

        assertThat(response.organizationId()).isEqualTo(42L);
        verify(payments).save(argThat(payment -> payment.getOrganizationId().equals(42L)));
    }

    @Test
    void createPaymentAppendsPaymentCapturedEventToTheOutbox() {
        CurrentUserContext.set(7L, 42L);
        var request = new PaymentDto.CreatePaymentRequest(90L, 3L, new BigDecimal("25.00"),
                "INR", "pay_1", "auth_1", "COMPLETED", OffsetDateTime.now(), 7L);
        when(payments.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment p = invocation.getArgument(0);
            return new Payment(11L, p.getOrganizationId(), p.getSaleId(), p.getPaymentMethodId(),
                    p.getAmount(), p.getCurrency(), p.getReferenceNo(), p.getAuthorizationCode(),
                    p.getStatus(), p.getPaidAt(), p.getReceivedBy(), OffsetDateTime.now());
        });

        service().createPayment(99L, request);

        ArgumentCaptor<PaymentCapturedEvent> captor = ArgumentCaptor.forClass(PaymentCapturedEvent.class);
        verify(outboxEventAppender).append(captor.capture());
        PaymentCapturedEvent event = captor.getValue();
        assertThat(event.organizationId()).isEqualTo(42L);
        assertThat(event.paymentId()).isEqualTo(11L);
        assertThat(event.saleId()).isEqualTo(90L);
        assertThat(event.aggregateType()).isEqualTo("PAYMENT");
        assertThat(event.eventType()).isEqualTo("PAYMENT_CAPTURED");
        assertThat(event.eventVersion()).isEqualTo(1);
        assertThat(event.amount()).isEqualByComparingTo("25.00");
    }
}
