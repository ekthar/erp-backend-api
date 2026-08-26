package com.none.erp.payment.domain.validation;

import com.none.erp.payment.application.dto.PaymentRefundDto;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.payment.domain.repository.SalexRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefundValidationPolicyTest {
    @Mock PaymentRepository payments;
    @Mock SalexRepository sales;
    @Mock RefundRepository refunds;

    @Test
    void usesOrganizationScopedPaymentQueries() {
        when(refunds.existsByPaymentIdAndStatusIn(eq(11L), anyList(), eq(42L))).thenReturn(false);
        when(payments.findAmountById(11L, 42L)).thenReturn(Optional.of(new BigDecimal("100.00")));
        when(refunds.findTotalRefundedAmountByPaymentId(11L, 42L)).thenReturn(Optional.of(new BigDecimal("20.00")));

        var result = new RefundValidationPolicy(payments, sales, refunds).validateAndCalculate(request(11L, "80.00"), 42L);

        assertThat(result.refundType()).isEqualTo(PaymentRefundDto.RefundType.FULL);
        assertThat(result.maxRefundableAmount()).isEqualByComparingTo("80.00");
        verify(payments).findAmountById(11L, 42L);
        verify(payments, never()).findAmountById(11L);
    }

    @Test
    void rejectsPaymentOutsideTheOrganization() {
        when(refunds.existsByPaymentIdAndStatusIn(eq(11L), anyList(), eq(42L))).thenReturn(false);
        when(payments.findAmountById(11L, 42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new RefundValidationPolicy(payments, sales, refunds)
                .validateAndCalculate(request(11L, "10.00"), 42L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Payment not found");
    }

    @Test
    void rejectsPendingRefundAndOverRefund() {
        when(refunds.existsByPaymentIdAndStatusIn(eq(11L), anyList(), eq(42L))).thenReturn(true);
        assertThatThrownBy(() -> new RefundValidationPolicy(payments, sales, refunds)
                .validateAndCalculate(request(11L, "10.00"), 42L))
                .isInstanceOf(IllegalStateException.class);

        reset(refunds);
        when(refunds.existsByPaymentIdAndStatusIn(eq(11L), anyList(), eq(42L))).thenReturn(false);
        when(payments.findAmountById(11L, 42L)).thenReturn(Optional.of(new BigDecimal("100.00")));
        when(refunds.findTotalRefundedAmountByPaymentId(11L, 42L)).thenReturn(Optional.of(new BigDecimal("20.00")));
        assertThatThrownBy(() -> new RefundValidationPolicy(payments, sales, refunds)
                .validateAndCalculate(request(11L, "80.01"), 42L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds maximum");
    }

    private PaymentRefundDto.CreateRefundRequest request(Long paymentId, String amount) {
        return new PaymentRefundDto.CreateRefundRequest(90L, paymentId, "RF-1",
                new BigDecimal(amount), "customer request", null, OffsetDateTime.now());
    }
}
