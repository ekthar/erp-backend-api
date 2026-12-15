package com.none.erp.payment.domain.validation;

import com.none.erp.payment.application.service.RefundService;
import com.none.erp.payment.domain.enums.RefundStatus;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockExecuteContext;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Refund-cap regression tests. The refundable cap is computed by
 * {@code JooqRefundRepository.findTotalRefundedAmountBy*}, which must count every refund that has
 * actually been approved to move money — APPROVED, PROCESSING and PROCESSED — and exclude the ones
 * that did not (PENDING_AUTHORIZATION requests, REJECTED and FAILED). Because the contributing
 * statuses live in the generated SQL, the query is executed against a jOOQ mock connection and the
 * issued statement's bindings are asserted. A second guard proves the state machine blocks
 * re-approving an already PROCESSED refund.
 */
@ExtendWith(MockitoExtension.class)
class RefundCapTest {

    private static final List<Object> CAPTURED_BINDINGS = new CopyOnWriteArrayList<>();
    private static final BigDecimal MOCKED_TOTAL = new BigDecimal("30.00");

    @Mock RefundRepository refunds;

    private final DSLContext dsl = DSL.using(new MockConnection(context -> {
        CAPTURED_BINDINGS.addAll(List.of(context.bindings()));
        Field<BigDecimal> total = DSL.field("total", BigDecimal.class);
        Record record = DSL.using(SQLDialect.POSTGRES).newRecord(total);
        record.set(total, MOCKED_TOTAL);
        return new MockResult[] { new MockResult(record) };
    }));

    @BeforeEach
    void resetCapture() {
        CAPTURED_BINDINGS.clear();
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void saleCapCountsApprovedProcessingAndProcessedRefunds() {
        var total = new com.none.erp.payment.infrastructure.persistence.jooq.JooqRefundRepository(dsl)
                .findTotalRefundedAmountBySaleId(9L, 42L);

        assertThat(total).contains(MOCKED_TOTAL);
        assertThat(CAPTURED_BINDINGS).contains(9L, 42L)
                .contains(RefundStatus.APPROVED.code(), RefundStatus.PROCESSING.code(), RefundStatus.PROCESSED.code())
                .doesNotContain(RefundStatus.PENDING_AUTHORIZATION.code(), RefundStatus.REJECTED.code(),
                        RefundStatus.FAILED.code());
    }

    @Test
    void paymentCapCountsApprovedProcessingAndProcessedRefunds() {
        var total = new com.none.erp.payment.infrastructure.persistence.jooq.JooqRefundRepository(dsl)
                .findTotalRefundedAmountByPaymentId(11L, 42L);

        assertThat(total).contains(MOCKED_TOTAL);
        assertThat(CAPTURED_BINDINGS).contains(11L, 42L)
                .contains(RefundStatus.APPROVED.code(), RefundStatus.PROCESSING.code(), RefundStatus.PROCESSED.code())
                .doesNotContain(RefundStatus.PENDING_AUTHORIZATION.code(), RefundStatus.REJECTED.code(),
                        RefundStatus.FAILED.code());
    }

    @Test
    void terminalRefundStatusesCannotTransitionAnywhere() {
        for (RefundStatus terminal : List.of(RefundStatus.PROCESSED, RefundStatus.REJECTED, RefundStatus.FAILED)) {
            assertThat(terminal.isTerminal()).isTrue();
            for (RefundStatus next : RefundStatus.values()) {
                assertThat(terminal.canTransitionTo(next))
                        .as("%s -> %s", terminal, next)
                        .isFalse();
            }
        }
    }

    @Test
    void reApprovingAProcessedRefundThrowsIllegalState() {
        Refund processed = new Refund(5L, 42L, 9L, 11L, "REF-1", new BigDecimal("10.00"),
                "damaged item", RefundStatus.PROCESSED.code(), OffsetDateTime.now());
        when(refunds.findByIdAndOrganizationId(5L, 42L)).thenReturn(java.util.Optional.of(processed));

        RefundService service = new RefundService(refunds, mock(RefundValidationPolicy.class),
                mock(OutboxEventAppender.class));
        CurrentUserContext.set(1L, 42L);

        assertThatThrownBy(() -> service.authorize(5L, true, "re-approve attempt"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PROCESSED");
        verifyRefundNeverUpdated();
    }

    private void verifyRefundNeverUpdated() {
        org.mockito.Mockito.verify(refunds, org.mockito.Mockito.never()).update(any(Long.class), any(Refund.class));
    }
}
