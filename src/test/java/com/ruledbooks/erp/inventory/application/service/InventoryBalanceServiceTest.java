package com.ruledbooks.erp.inventory.application.service;

import com.ruledbooks.erp.inventory.domain.exception.InventoryExceptions;
import com.ruledbooks.erp.inventory.domain.repository.InventoryBalanceRepository;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryBalanceServiceTest {

    @Mock
    private InventoryBalanceRepository balanceRepository;

    private InventoryBalanceService balanceService;

    @BeforeEach
    void setUp() {
        balanceService = new InventoryBalanceService(balanceRepository);
        CurrentUserContext.set(7L, 42L);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void rejectsBalanceListForWarehouseOutsideCurrentOrganization() {
        when(balanceRepository.warehouseExists(10L, 42L)).thenReturn(false);

        assertThatThrownBy(() -> balanceService.list(10L, null, null, null, 0, 20))
                .isInstanceOf(InventoryExceptions.WarehouseNotFound.class);

        verify(balanceRepository, never()).count(10L, null, null, null, 42L);
    }

    @Test
    void rejectsInvalidPaginationBeforeQueryingDatabase() {
        assertThatThrownBy(() -> balanceService.list(10L, null, null, null, -1, 20))
                .isInstanceOf(IllegalArgumentException.class);

        verify(balanceRepository, never()).warehouseExists(10L, 42L);
    }
}
