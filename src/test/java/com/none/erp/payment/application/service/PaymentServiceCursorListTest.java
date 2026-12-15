package com.none.erp.payment.application.service;

import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.payment.application.dto.PaymentDto.PaymentResponse;
import com.none.erp.payment.domain.model.Payment;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Mockito test of the keyset (cursor) list plumbing for payments: {@code afterId} must flow
 * into the repository's {@code findAllWithSearchAfter} overload and produce a PageResponse
 * with the documented "unknown totals" sentinel ({@code totalElements = -1}). The jOOQ
 * condition construction is thin DSLContext composition and is NOT exercised here — that
 * needs an integration test against a real database.
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceCursorListTest {

    private static final Long ORG = 42L;

    @Mock PaymentRepository payments;
    @Mock com.none.erp.payment.domain.repository.RefundRepository refundRepository;
    @Mock SaleRepository saleRepository;
    @Mock OutboxEventAppender outboxEventAppender;

    @AfterEach
    void clear() { CurrentUserContext.clear(); }

    @Test
    void cursorListDelegatesToFindAllAfterWithoutCountOrOffset() {
        CurrentUserContext.set(7L, ORG);
        PaymentService service = service();

        when(payments.findAllWithSearchAfter(ORG, null, 1000L, 20))
                .thenReturn(List.of(payment(500L)));

        PageResponse<PaymentResponse> response =
                service.getAllPayments(null, 1000L, 20);

        assertThat(response.totalElements()).isEqualTo(-1);
        assertThat(response.totalPages()).isZero();
        assertThat(response.content()).hasSize(1);
        verify(payments).findAllWithSearchAfter(ORG, null, 1000L, 20);
        verifyNoMoreInteractions(payments); // no count(), no findAllWithSearch() in cursor mode
    }

    @Test
    void cursorListForwardsSearchFilter() {
        CurrentUserContext.set(7L, ORG);
        PaymentService service = service();

        when(payments.findAllWithSearchAfter(ORG, "pay_1", 900L, 10)).thenReturn(List.of());

        PageResponse<PaymentResponse> response =
                service.getAllPayments("pay_1", 900L, 10);

        assertThat(response.totalElements()).isEqualTo(-1);
        assertThat(response.content()).isEmpty();
    }

    private PaymentService service() {
        return new PaymentService(payments, refundRepository, saleRepository, outboxEventAppender);
    }

    private static Payment payment(Long id) {
        return new Payment(id, ORG, 90L, 3L, new BigDecimal("25.00"),
                "INR", "pay_1", "auth_1", "COMPLETED", OffsetDateTime.now(), 7L, OffsetDateTime.now());
    }
}
