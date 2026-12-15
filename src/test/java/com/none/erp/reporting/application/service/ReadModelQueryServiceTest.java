package com.none.erp.reporting.application.service;

import com.none.erp.reporting.application.dto.ReportingReadModelDto;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Query-service pagination + org-scoping unit tests. The reporting jOOQ repository is mocked so
 * these stay unit-level and only the service's scoping/pagination rules are under test.
 */
@ExtendWith(MockitoExtension.class)
class ReadModelQueryServiceTest {

    private static final String SUPERADMIN = "SUPERADMIN";
    private static final LocalDate FROM = LocalDate.of(2026, 8, 1);
    private static final LocalDate TO = LocalDate.of(2026, 8, 31);

    @Mock
    ReportingReadModelRepository repository;

    @InjectMocks
    ReadModelQueryService service;

    @AfterEach
    void clear() {
        CurrentUserContext.clear();
    }

    @Test
    void scopedUserQueriesWithTheirOwnOrganizationAndCorrectOffset() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findDailySales(eq(42L), eq(FROM), eq(TO), eq(20), eq(10)))
                .thenReturn(List.of());

        service.dailySales(FROM, TO, 2, 10); // page 2, size 10 -> offset 20

        verify(repository).findDailySales(42L, FROM, TO, 20, 10);
    }

    @Test
    void superadminQueriesCrossTenantWithNullOrganization() {
        CurrentUserContext.set(1L, null, List.of(SUPERADMIN));
        when(repository.findSalesByProduct(isNull(), eq(FROM), eq(TO), eq(0), eq(50)))
                .thenReturn(List.of());

        List<ReportingReadModelDto.SalesByProductRow> result = service.salesByProduct(FROM, TO, 0, 50);

        assertThat(result).isEmpty();
        verify(repository).findSalesByProduct(null, FROM, TO, 0, 50);
    }

    @Test
    void nonSuperadminWithoutOrganizationIsRejected() {
        CurrentUserContext.set(7L, null, List.of()); // regular user, no org context

        assertThatThrownBy(() -> service.taxSummary(FROM, TO, 0, 50))
                .isInstanceOf(MissingOrganizationContextException.class);
    }

    @Test
    void invalidPageIsRejected() {
        CurrentUserContext.set(7L, 42L);
        assertThatThrownBy(() -> service.dailySales(FROM, TO, -1, 50))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void invalidSizeIsRejected() {
        CurrentUserContext.set(7L, 42L);
        assertThatThrownBy(() -> service.dailySales(FROM, TO, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.dailySales(FROM, TO, 0, 201))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unorderedDatesAreRejected() {
        CurrentUserContext.set(7L, 42L);
        assertThatThrownBy(() -> service.dailySales(TO, FROM, 0, 50))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
